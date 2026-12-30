package com.urbanmove.incidents.application;

import com.urbanmove.incidents.application.port.in.PageQuery;
import com.urbanmove.incidents.application.port.in.PageResult;
import com.urbanmove.incidents.application.port.in.ReportIncidentCommand;
import com.urbanmove.incidents.application.port.in.Requester;
import com.urbanmove.incidents.application.port.in.Role;
import com.urbanmove.incidents.application.port.out.IdempotencyKeys;
import com.urbanmove.incidents.application.port.out.IncidentRepository;
import com.urbanmove.incidents.domain.DomainEvent;
import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import com.urbanmove.incidents.domain.IncidentType;
import com.urbanmove.incidents.domain.UserId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IncidentServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final UUID RESOURCE = UUID.randomUUID();
    private static final Requester USER = requester(Role.USER);
    private static final Requester WORKER = requester(Role.MAINTENANCE);
    private static final Requester ADMIN = requester(Role.ADMIN);
    private static final PageQuery PAGE = new PageQuery(0, 20);

    private final MemoryIncidents incidents = new MemoryIncidents();
    private final MemoryKeys keys = new MemoryKeys();
    private final List<DomainEvent> events = new ArrayList<>();
    private final IncidentService service = new IncidentService(incidents, keys, events::add,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private static Requester requester(Role role) {
        return new Requester(new UserId(UUID.randomUUID()), Set.of(role));
    }

    private static ReportIncidentCommand command(Requester requester) {
        return new ReportIncidentCommand(requester, RESOURCE, IncidentType.BLOCKED, "Blocked wheel", "key");
    }

    @Test
    void replaysTheOriginalReportEvenAfterResolution() {
        Incident incident = service.report(command(USER));
        Incident resolved = service.resolve(incident.id(), "Unlocked", WORKER);

        assertThat(incident.reportedAt()).isEqualTo(NOW);
        assertThat(resolved.resolvedAt()).isEqualTo(NOW);
        assertThat(resolved.resolvedBy()).isEqualTo(WORKER.userId());
        assertThat(service.report(command(USER))).isEqualTo(incident);
        assertThat(service.get(incident.id(), USER)).isEqualTo(resolved);
        assertThat(events).containsExactly(incident.reportedEvent());
        assertThatThrownBy(() -> service.resolve(incident.id(), "Again", ADMIN))
                .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.code()).isEqualTo("INVALID_STATE"));
    }

    @Test
    void scopesKeysAndReadAccessToTheReporter() {
        Incident own = service.report(command(USER));
        Incident other = service.report(command(ADMIN));

        assertThat(other.id()).isNotEqualTo(own.id());
        assertThat(service.list(Optional.empty(), Optional.empty(), PAGE, USER).items()).containsExactly(own);
        assertThat(service.list(Optional.empty(), Optional.of(RESOURCE), PAGE, WORKER).items())
                .containsExactlyInAnyOrder(own, other);
        assertThat(service.get(own.id(), ADMIN)).isEqualTo(own);
        assertThatThrownBy(() -> service.get(other.id(), USER)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.resolve(own.id(), "Fixed", USER)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.report(command(requester(Role.SYSTEM)))).isInstanceOf(ForbiddenException.class);
        assertThat(events).hasSize(2);
    }

    @Test
    void rejectsInvalidInputWithoutPersistingChanges() {
        assertThatThrownBy(() -> service.report(new ReportIncidentCommand(USER, RESOURCE, IncidentType.OTHER,
                " ", "key"))).isInstanceOf(InvalidRequestException.class);
        assertThat(keys.find(USER.userId(), "key")).isEmpty();
        assertThat(events).isEmpty();

        Incident incident = service.report(command(USER));
        assertThatThrownBy(() -> service.resolve(incident.id(), "", ADMIN)).isInstanceOf(InvalidRequestException.class);
        assertThat(service.get(incident.id(), USER)).isEqualTo(incident);
        assertThatThrownBy(() -> service.get(UUID.randomUUID(), USER)).isInstanceOfSatisfying(NotFoundException.class,
                e -> assertThat(e.code()).isEqualTo("INCIDENT_NOT_FOUND"));
    }

    @Test
    void theSameKeyWithOtherDataIsAConflict() {
        ReportIncidentCommand first = new ReportIncidentCommand(USER, RESOURCE, IncidentType.BREAKDOWN, "Flat tyre", "k");
        service.report(first);

        for (ReportIncidentCommand command : List.of(
                new ReportIncidentCommand(USER, UUID.randomUUID(), IncidentType.BREAKDOWN, "Flat tyre", "k"),
                new ReportIncidentCommand(USER, RESOURCE, IncidentType.OTHER, "Flat tyre", "k"),
                new ReportIncidentCommand(USER, RESOURCE, IncidentType.BREAKDOWN, "Broken light", "k"))) {
            assertThatThrownBy(() -> service.report(command)).isInstanceOfSatisfying(ConflictException.class,
                    e -> assertThat(e.code()).isEqualTo("IDEMPOTENCY_KEY_CONFLICT"));
        }
        assertThat(events).hasSize(1);
    }

    @Test
    void losingTheKeyRaceDoesNotInsertOrPublish() {
        keys.concurrentSave = true;
        assertThatThrownBy(() -> service.report(command(USER))).isInstanceOfSatisfying(ConflictException.class,
                e -> assertThat(e.code()).isEqualTo("IDEMPOTENCY_KEY_CONFLICT"));
        assertThat(incidents.rows).isEmpty();
        assertThat(events).isEmpty();
    }

    @Test
    void losingTheResolutionRaceIsAlsoAConflict() {
        Incident incident = service.report(command(USER));
        incidents.concurrentResolution = true;
        assertThatThrownBy(() -> service.resolve(incident.id(), "Late", ADMIN))
                .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.code()).isEqualTo("INVALID_STATE"));
        assertThat(service.get(incident.id(), USER).resolution()).isEqualTo("First");
        assertThat(events).hasSize(1);
    }

    private static final class MemoryKeys implements IdempotencyKeys {

        private record Key(UserId user, String key) {
        }

        private final Map<Key, UUID> entries = new HashMap<>();
        private boolean concurrentSave;

        @Override
        public Optional<UUID> find(UserId user, String key) {
            return Optional.ofNullable(entries.get(new Key(user, key)));
        }

        @Override
        public boolean save(UserId user, String key, UUID createdId) {
            return !concurrentSave && entries.putIfAbsent(new Key(user, key), createdId) == null;
        }
    }

    private static final class MemoryIncidents implements IncidentRepository {

        private final Map<UUID, Incident> rows = new HashMap<>();
        private boolean concurrentResolution;

        @Override
        public void insert(Incident incident) {
            rows.put(incident.id(), incident);
        }

        @Override
        public Optional<Incident> findById(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public boolean updateIfStatus(Incident incident, IncidentStatus expected) {
            if (concurrentResolution) {
                rows.computeIfPresent(incident.id(), (id, current) -> current.resolve(WORKER.userId(), "First", NOW));
            }
            Incident current = rows.get(incident.id());
            return current != null && current.status() == expected && rows.replace(incident.id(), current, incident);
        }

        @Override
        public PageResult<Incident> find(Optional<UserId> reporter, Optional<IncidentStatus> status,
                                         Optional<UUID> resourceId, PageQuery page) {
            List<Incident> matches = rows.values().stream()
                    .filter(i -> reporter.isEmpty() || reporter.get().equals(i.reportedBy()))
                    .filter(i -> status.isEmpty() || status.get() == i.status())
                    .filter(i -> resourceId.isEmpty() || resourceId.get().equals(i.resourceId()))
                    .sorted(Comparator.comparing(Incident::reportedAt).reversed().thenComparing(Incident::id))
                    .toList();
            List<Incident> items = matches.stream().skip((long) page.page() * page.size()).limit(page.size()).toList();
            return new PageResult<>(items, page.page(), page.size(), matches.size());
        }
    }
}
