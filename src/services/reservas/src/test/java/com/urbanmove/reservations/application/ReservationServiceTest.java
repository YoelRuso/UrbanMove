package com.urbanmove.reservations.application;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.application.port.out.IdempotencyKeys;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.application.port.out.ResourceAvailability;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationEvent;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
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

/** Prueba la aplicación sin Spring: los puertos de salida se sustituyen por dobles en memoria. */
class ReservationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-17T10:00:00Z");
    private static final Duration VALIDITY = Duration.ofMinutes(15);

    private final InMemoryReservations reservations = new InMemoryReservations();
    private final FakeAvailability availability = new FakeAvailability();
    private final List<ReservationEvent> events = new ArrayList<>();
    private final EventPublisher publisher = events::add;
    private final MutableClock clock = new MutableClock(NOW);
    private final InMemoryIdempotencyKeys keys = new InMemoryIdempotencyKeys();
    private final ReservationService service =
            new ReservationService(reservations, availability, publisher, keys, clock, VALIDITY);

    private final Requester alice = user();
    private final Requester bob = user();
    private final Requester admin = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.ADMIN));
    private final Requester system = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.SYSTEM));
    private final ResourceId resource = new ResourceId(UUID.randomUUID());

    @Test
    void createSavesReservationInTheResourceZoneAndPublishesEvent() {
        Reservation reservation = service.create(command(alice, resource));

        assertThat(reservation.userId()).isEqualTo(alice.userId());
        assertThat(reservation.zone()).isEqualTo(new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888")));
        assertThat(reservations.findById(reservation.id())).map(Reservation::status).contains(ReservationStatus.CREATED);
        assertThat(events).extracting(ReservationEvent::type).containsExactly(ReservationEvent.VEHICLE_RESERVED);
    }

    @Test
    void sameIdempotencyKeyReturnsTheOriginalReservationWithoutPublishingAgain() {
        Reservation first = service.create(command(alice, resource, "key-1"));
        Reservation again = service.create(command(alice, resource, "key-1"));

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(events).hasSize(1);
    }

    @Test
    void idempotencyKeyIsPerUser() {
        service.create(command(alice, resource, "key-1"));

        assertThatThrownBy(() -> service.create(command(bob, resource, "key-1")))
                .isInstanceOf(ResourceUnavailableException.class);
    }

    @Test
    void reusingAnIdempotencyKeyForAnotherResourceIsAConflict() {
        service.create(command(alice, resource, "key-1"));

        assertThatThrownBy(() -> service.create(command(alice, new ResourceId(UUID.randomUUID()), "key-1")))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void anIdempotencyKeySavedConcurrentlyIsAConflictAndPublishesNothing() {
        keys.concurrentSave = true;

        assertThatThrownBy(() -> service.create(command(alice, resource, "key-1")))
                .isInstanceOf(IdempotencyKeyConflictException.class);
        assertThat(events).isEmpty();
    }

    @Test
    void eventsCarryTheReservationData() {
        Reservation reservation = service.create(command(alice, resource));

        ReservationEvent event = events.getFirst();
        assertThat(event.reservationId()).isEqualTo(reservation.id());
        assertThat(event.userId()).isEqualTo(alice.userId());
        assertThat(event.resourceId()).isEqualTo(resource);
        assertThat(event.zone()).isEqualTo(reservation.zone());
        assertThat(event.expiresAt()).isEqualTo(reservation.expiresAt());
    }

    @Test
    void doesNotReserveAResourceThatAlreadyHasAnActiveReservation() {
        service.create(command(alice, resource));

        assertThatThrownBy(() -> service.create(command(bob, resource)))
                .isInstanceOf(ResourceUnavailableException.class);
        assertThat(reservations.data).hasSize(1);
        assertThat(events).hasSize(1);
    }

    @Test
    void reservesAgainAfterTheReservationIsCancelled() {
        Reservation first = service.create(command(alice, resource));
        service.cancel(first.id(), alice);

        Reservation second = service.create(command(bob, resource));

        assertThat(second.status()).isEqualTo(ReservationStatus.CREATED);
    }

    @Test
    void doesNotReserveWhenAvailabilitySaysNotReservableOrUnknown() {
        availability.reservable = false;
        assertThatThrownBy(() -> service.create(command(alice, resource)))
                .isInstanceOf(ResourceUnavailableException.class);

        availability.known = false;
        assertThatThrownBy(() -> service.create(command(alice, resource)))
                .isInstanceOf(ResourceUnavailableException.class);
        assertThat(reservations.data).isEmpty();
    }

    @Test
    void failsClosedWhenAvailabilityIsUnreachable() {
        availability.unreachable = true;

        assertThatThrownBy(() -> service.create(command(alice, resource)))
                .isInstanceOf(AvailabilityUnreachableException.class);
        assertThat(reservations.data).isEmpty();
        assertThat(events).isEmpty();
    }

    @Test
    void onlyUsersCanCreateReservations() {
        assertThatThrownBy(() -> service.create(command(admin, resource)))
                .isInstanceOf(ReservationAccessDeniedException.class);
    }

    @Test
    void ownerAdminAndSystemCanReadAReservationButOthersCannot() {
        Reservation reservation = service.create(command(alice, resource));

        assertThat(service.get(reservation.id(), alice).id()).isEqualTo(reservation.id());
        assertThat(service.get(reservation.id(), admin).id()).isEqualTo(reservation.id());
        assertThat(service.get(reservation.id(), system).id()).isEqualTo(reservation.id());
        assertThatThrownBy(() -> service.get(reservation.id(), bob))
                .isInstanceOf(ReservationAccessDeniedException.class);
    }

    @Test
    void failsWhenReservationDoesNotExist() {
        assertThatThrownBy(() -> service.get(ReservationId.newId(), alice))
                .isInstanceOf(ReservationNotFoundException.class);
    }

    @Test
    void usersListOnlyTheirReservationsAndAdminsListAll() {
        service.create(command(alice, resource));
        service.create(command(bob, new ResourceId(UUID.randomUUID())));

        PageQuery page = new PageQuery(0, 20);
        assertThat(service.list(Optional.empty(), page, alice).items())
                .extracting(Reservation::userId).containsExactly(alice.userId());
        assertThat(service.list(Optional.empty(), page, admin).total()).isEqualTo(2);
        assertThat(service.list(Optional.of(ReservationStatus.CONFIRMED), page, admin).items()).isEmpty();
    }

    @Test
    void onlyTheOwnerConfirmsAndConfirmingPublishesNoEvent() {
        Reservation reservation = service.create(command(alice, resource));

        assertThatThrownBy(() -> service.confirm(reservation.id(), bob))
                .isInstanceOf(ReservationAccessDeniedException.class);

        Reservation confirmed = service.confirm(reservation.id(), alice);

        assertThat(confirmed.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(events).extracting(ReservationEvent::type).containsExactly(ReservationEvent.VEHICLE_RESERVED);
    }

    @Test
    void cancelPublishesEvent() {
        Reservation reservation = service.create(command(alice, resource));

        Reservation cancelled = service.cancel(reservation.id(), alice);

        assertThat(cancelled.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(events).extracting(ReservationEvent::type).endsWith(ReservationEvent.RESERVATION_CANCELLED);
    }

    @Test
    void confirmFailsWhenAnotherOperationChangedTheReservationFirst() {
        Reservation reservation = service.create(command(alice, resource));
        reservations.concurrentStatus = ReservationStatus.EXPIRED;

        assertThatThrownBy(() -> service.confirm(reservation.id(), alice))
                .isInstanceOf(ReservationConflictException.class);
    }

    @Test
    void expireDueExpiresOnlyOverdueCreatedReservations() {
        Reservation overdue = service.create(command(alice, resource));
        Reservation confirmed = service.create(command(alice, new ResourceId(UUID.randomUUID())));
        service.confirm(confirmed.id(), alice);
        clock.now = NOW.plus(VALIDITY).minusSeconds(1);
        Reservation recent = service.create(command(bob, new ResourceId(UUID.randomUUID())));

        clock.now = NOW.plus(VALIDITY);
        int expired = service.expireDue(system);

        assertThat(expired).isEqualTo(1);
        assertThat(reservations.findById(overdue.id())).map(Reservation::status).contains(ReservationStatus.EXPIRED);
        assertThat(reservations.findById(confirmed.id())).map(Reservation::status).contains(ReservationStatus.CONFIRMED);
        assertThat(reservations.findById(recent.id())).map(Reservation::status).contains(ReservationStatus.CREATED);
        assertThat(events).extracting(ReservationEvent::type).endsWith(ReservationEvent.RESERVATION_EXPIRED);
    }

    @Test
    void onlySystemCanExpire() {
        assertThatThrownBy(() -> service.expireDue(admin)).isInstanceOf(ReservationAccessDeniedException.class);
    }

    private static Requester user() {
        return new Requester(new UserId(UUID.randomUUID()), Set.of(Role.USER));
    }

    /** Repositorio en memoria con las mismas reglas que la base: una activa por recurso y updates condicionales. */
    private static final class InMemoryReservations implements ReservationRepository {
        final Map<ReservationId, Reservation> data = new HashMap<>();
        final Map<ReservationId, ReservationStatus> stored = new HashMap<>();
        /** Si no es null, simula que otra operación dejó la reserva en este estado justo antes de guardar. */
        ReservationStatus concurrentStatus;

        @Override
        public boolean insertIfResourceFree(Reservation reservation) {
            boolean taken = data.values().stream().anyMatch(r -> r.resourceId().equals(reservation.resourceId())
                    && stored.get(r.id()).isActive());
            if (taken) {
                return false;
            }
            data.put(reservation.id(), reservation);
            stored.put(reservation.id(), reservation.status());
            return true;
        }

        @Override
        public boolean updateIfStatus(Reservation reservation, ReservationStatus expected) {
            ReservationStatus current = concurrentStatus != null ? concurrentStatus : stored.get(reservation.id());
            if (current != expected) {
                return false;
            }
            data.put(reservation.id(), reservation);
            stored.put(reservation.id(), reservation.status());
            return true;
        }

        @Override
        public Optional<Reservation> findById(ReservationId id) {
            Reservation r = data.get(id);
            return r == null ? Optional.empty() : Optional.of(copy(r));
        }

        @Override
        public PageResult<Reservation> find(Optional<UserId> user, Optional<ReservationStatus> status, PageQuery page) {
            List<Reservation> all = data.values().stream()
                    .filter(r -> user.map(r.userId()::equals).orElse(true))
                    .filter(r -> status.map(s -> stored.get(r.id()) == s).orElse(true))
                    .map(InMemoryReservations::copy)
                    .toList();
            return new PageResult<>(all, page.page(), page.size(), all.size());
        }

        @Override
        public List<Reservation> findDueForExpiration(Instant now, int limit) {
            return data.values().stream()
                    .filter(r -> stored.get(r.id()) == ReservationStatus.CREATED && !now.isBefore(r.expiresAt()))
                    .sorted(Comparator.comparing(Reservation::expiresAt))
                    .limit(limit)
                    .map(InMemoryReservations::copy)
                    .toList();
        }

        /** Devuelve una copia, como haría la base, para que el servicio no modifique lo guardado. */
        private static Reservation copy(Reservation r) {
            return Reservation.restore(r.id(), r.userId(), r.resourceId(), r.zone(), r.status(), r.createdAt(),
                    r.expiresAt(), r.confirmedAt().orElse(null), r.cancelledAt().orElse(null));
        }
    }

    private static CreateReservationCommand command(Requester requester, ResourceId resource) {
        return command(requester, resource, UUID.randomUUID().toString());
    }

    private static CreateReservationCommand command(Requester requester, ResourceId resource, String key) {
        return new CreateReservationCommand(requester, resource, key);
    }

    private static final class InMemoryIdempotencyKeys implements IdempotencyKeys {
        final Map<String, ReservationId> data = new HashMap<>();
        boolean concurrentSave;

        @Override
        public Optional<ReservationId> find(UserId user, String key) {
            return Optional.ofNullable(data.get(user.value() + "/" + key));
        }

        @Override
        public boolean save(UserId user, String key, ReservationId reservation) {
            if (concurrentSave) {
                return false;
            }
            return data.putIfAbsent(user.value() + "/" + key, reservation) == null;
        }
    }

    private static final class FakeAvailability implements ResourceGateway {
        boolean known = true;
        boolean reservable = true;
        boolean unreachable;

        @Override
        public Optional<ResourceAvailability> availabilityOf(ResourceId resourceId) {
            if (unreachable) {
                throw new AvailabilityUnreachableException("down");
            }
            return known ? Optional.of(new ResourceAvailability(reservable, new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888")))) : Optional.empty();
        }
    }

    private static final class MutableClock extends Clock {
        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
