package com.urbanmove.incidents.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IncidentTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final UUID RESOURCE = UUID.randomUUID();
    private static final UserId REPORTER = new UserId(UUID.randomUUID());
    private static final UserId WORKER = new UserId(UUID.randomUUID());

    private static Incident report(String description) {
        return Incident.report(RESOURCE, IncidentType.BREAKDOWN, description, REPORTER, NOW);
    }

    @Test
    void reportsWithoutExposingFreeTextOrTheReporterInTheEvent() {
        Incident incident = report("Broken lock");

        assertThat(incident.status()).isEqualTo(IncidentStatus.REPORTED);
        assertThat(incident.resolvedBy()).isNull();
        assertThat(incident.resolvedAt()).isNull();
        assertThat(incident.resolution()).isNull();
        DomainEvent event = incident.reportedEvent();
        assertThat(event.type()).isEqualTo("IncidentReported");
        assertThat(event.aggregateId()).isEqualTo(incident.id());
        assertThat(event.occurredAt()).isEqualTo(NOW);
        assertThat(event.payload()).hasSize(3).containsEntry("incidentId", incident.id())
                .containsEntry("resourceId", RESOURCE).containsEntry("type", IncidentType.BREAKDOWN);
    }

    @Test
    void resolvesOnlyOnceAndPreservesTheOriginalReport() {
        Incident original = report("Broken lock");
        Incident resolved = original.resolve(WORKER, "Replaced lock", NOW.plusSeconds(60));

        assertThat(resolved.status()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(resolved.resolvedBy()).isEqualTo(WORKER);
        assertThat(resolved.resolvedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(resolved.resolution()).isEqualTo("Replaced lock");
        assertThat(resolved.originalReport()).isEqualTo(original);
        assertThatThrownBy(() -> resolved.resolve(WORKER, "Fixed again", NOW.plusSeconds(90)))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void rejectsBlankDescriptions(String description) {
        assertThatThrownBy(() -> report(description)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enforcesTextLimitsAndChronology() {
        String longest = "x".repeat(500);
        Incident incident = report(longest);
        assertThat(incident.resolve(WORKER, longest, NOW).resolution()).isEqualTo(longest);
        assertThatThrownBy(() -> report(longest + "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> incident.resolve(WORKER, longest + "x", NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> incident.resolve(WORKER, "", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> incident.resolve(WORKER, "Fixed", NOW.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
