package com.urbanmove.rides.application;

import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.application.port.in.Requester;
import com.urbanmove.rides.application.port.in.Role;
import com.urbanmove.rides.application.port.in.StartRideCommand;
import com.urbanmove.rides.application.port.out.IdempotencyKeys;
import com.urbanmove.rides.application.port.out.ReservationSnapshot;
import com.urbanmove.rides.application.port.out.ReservationState;
import com.urbanmove.rides.application.port.out.ResourceAvailability;
import com.urbanmove.rides.application.port.out.RideRepository;
import com.urbanmove.rides.application.port.out.ZoneInfo;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideEvent;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.Tariff;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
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

/** Prueba las reglas de la aplicación con dobles en memoria de los puertos de salida. */
class RideServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T09:03:30Z");
    private static final Tariff TARIFF = new Tariff(new Money(new BigDecimal("0.20"), "EUR"));

    private final UserId user = new UserId(UUID.randomUUID());
    private final Requester requester = new Requester(user, Set.of(Role.USER));
    private final ResourceId resource = new ResourceId(UUID.randomUUID());
    private final ZoneId origin = new ZoneId(UUID.randomUUID());
    private final ZoneId destination = new ZoneId(UUID.randomUUID());

    private final InMemoryRides rides = new InMemoryRides();
    private final InMemoryKeys keys = new InMemoryKeys();
    private final List<RideEvent> published = new ArrayList<>();
    private final Map<ReservationId, ReservationSnapshot> reservations = new HashMap<>();
    private final Map<ResourceId, ResourceAvailability> resources = new HashMap<>();
    private final Map<ZoneId, ZoneInfo> zones = new HashMap<>();
    private Dependency down;
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private RideService service() {
        return new RideService(rides, keys, published::add,
                id -> {
                    failIfDown(Dependency.RESERVATIONS);
                    return Optional.ofNullable(reservations.get(id));
                },
                id -> {
                    failIfDown(Dependency.AVAILABILITY);
                    return Optional.ofNullable(resources.get(id));
                },
                id -> {
                    failIfDown(Dependency.ZONES);
                    return Optional.ofNullable(zones.get(id));
                },
                TARIFF, clock);
    }

    private void failIfDown(Dependency dependency) {
        if (dependency == down) {
            throw new DependencyUnreachableException(dependency, dependency + " is down");
        }
    }

    private StartRideCommand withoutReservation(String key) {
        return new StartRideCommand(requester, resource, Optional.empty(), key);
    }

    private StartRideCommand withReservation(ReservationId reservation, String key) {
        return new StartRideCommand(requester, resource, Optional.of(reservation), key);
    }

    private ReservationId reservation(UserId owner, ResourceId res, ReservationState state, Instant expiresAt) {
        ReservationId id = new ReservationId(UUID.randomUUID());
        reservations.put(id, new ReservationSnapshot(owner, res, origin, state, expiresAt));
        return id;
    }

    private Ride startedRide() {
        resources.put(resource, new ResourceAvailability(true, origin));
        return service().start(withoutReservation("start"));
    }

    // --- Iniciar sin reserva ---

    @Test
    void startsWithoutReservationWhenTheResourceIsAvailable() {
        resources.put(resource, new ResourceAvailability(true, origin));

        Ride ride = service().start(withoutReservation("k1"));

        assertThat(ride.status()).isEqualTo(RideStatus.IN_PROGRESS);
        assertThat(ride.userId()).isEqualTo(user);
        assertThat(ride.originZone()).as("la zona la da Disponibilidad").isEqualTo(origin);
        assertThat(ride.reservationId()).isEmpty();
        assertThat(rides.findById(ride.id())).isPresent();
        assertThat(published).extracting(RideEvent::type).containsExactly(RideEvent.RIDE_STARTED);
    }

    @Test
    void unknownResourceIs404() {
        assertThatThrownBy(() -> service().start(withoutReservation("k1")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aResourceThatIsNotReservableCannotStartARide() {
        resources.put(resource, new ResourceAvailability(false, origin));

        assertThatThrownBy(() -> service().start(withoutReservation("k1")))
                .isInstanceOf(ResourceUnavailableException.class);
        assertThat(published).isEmpty();
    }

    @Test
    void aResourceWithARideInProgressCannotStartAnother() {
        startedRide();
        Requester other = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.USER));

        assertThatThrownBy(() -> service().start(new StartRideCommand(other, resource, Optional.empty(), "k2")))
                .isInstanceOf(ResourceUnavailableException.class);
    }

    @Test
    void availabilityDownIs503AndNothingStarts() {
        down = Dependency.AVAILABILITY;

        assertThatThrownBy(() -> service().start(withoutReservation("k1")))
                .isInstanceOf(DependencyUnreachableException.class)
                .extracting(e -> ((DependencyUnreachableException) e).code()).isEqualTo("AVAILABILITY_UNREACHABLE");
        assertThat(rides.all).isEmpty();
    }

    // --- Iniciar con reserva ---

    @Test
    void startsWithAnActiveReservationTakingTheZoneFromIt() {
        ReservationId id = reservation(user, resource, ReservationState.CONFIRMED, NOW.minusSeconds(1));
        down = Dependency.AVAILABILITY;

        Ride ride = service().start(withReservation(id, "k1"));

        assertThat(ride.reservationId()).contains(id);
        assertThat(ride.originZone()).isEqualTo(origin);
    }

    @Test
    void aCreatedReservationIsActiveUntilItExpires() {
        ReservationId id = reservation(user, resource, ReservationState.CREATED, NOW.plusSeconds(1));

        assertThat(service().start(withReservation(id, "k1")).reservationId()).contains(id);
    }

    @Test
    void anOverdueCreatedReservationIsNotActive() {
        ReservationId id = reservation(user, resource, ReservationState.CREATED, NOW);

        assertThatThrownBy(() -> service().start(withReservation(id, "k1")))
                .isInstanceOf(ReservationNotActiveException.class);
    }

    @Test
    void cancelledExpiredOrUsedReservationsAreNotActive() {
        for (ReservationState state : List.of(ReservationState.CANCELLED, ReservationState.EXPIRED,
                ReservationState.USED)) {
            ReservationId id = reservation(user, resource, state, NOW.plusSeconds(60));

            assertThatThrownBy(() -> service().start(withReservation(id, "k-" + state)))
                    .as(state.name()).isInstanceOf(ReservationNotActiveException.class);
        }
    }

    @Test
    void unknownReservationIs404() {
        assertThatThrownBy(() -> service().start(withReservation(new ReservationId(UUID.randomUUID()), "k1")))
                .isInstanceOf(ReservationNotFoundException.class);
    }

    @Test
    void aReservationOfAnotherUserIs403() {
        ReservationId id = reservation(new UserId(UUID.randomUUID()), resource, ReservationState.CONFIRMED, NOW);

        assertThatThrownBy(() -> service().start(withReservation(id, "k1")))
                .isInstanceOf(RideAccessDeniedException.class);
    }

    @Test
    void aReservationForAnotherResourceIs400() {
        ReservationId id = reservation(user, new ResourceId(UUID.randomUUID()), ReservationState.CONFIRMED, NOW);

        assertThatThrownBy(() -> service().start(withReservation(id, "k1")))
                .isInstanceOf(ReservationResourceMismatchException.class);
    }

    @Test
    void aReservationCannotBeUsedTwice() {
        ReservationId id = reservation(user, resource, ReservationState.CONFIRMED, NOW);
        Ride first = service().start(withReservation(id, "k1"));
        clock = Clock.fixed(NOW.plusSeconds(600), ZoneOffset.UTC);
        zones.put(destination, new ZoneInfo(destination, true));
        service().finish(first.id(), destination, requester);

        // Reservas aún no la ha marcado como USED, pero la base de Viajes no deja repetirla.
        assertThatThrownBy(() -> service().start(withReservation(id, "k2")))
                .isInstanceOf(ReservationNotActiveException.class);
    }

    @Test
    void reservationsDownIs503() {
        ReservationId id = reservation(user, resource, ReservationState.CONFIRMED, NOW);
        down = Dependency.RESERVATIONS;

        assertThatThrownBy(() -> service().start(withReservation(id, "k1")))
                .isInstanceOf(DependencyUnreachableException.class)
                .extracting(e -> ((DependencyUnreachableException) e).code()).isEqualTo("RESERVATIONS_UNREACHABLE");
    }

    // --- Permisos e idempotencia al iniciar ---

    @Test
    void onlyUsersStartRides() {
        Requester admin = new Requester(user, Set.of(Role.ADMIN));
        resources.put(resource, new ResourceAvailability(true, origin));

        assertThatThrownBy(() -> service().start(new StartRideCommand(admin, resource, Optional.empty(), "k1")))
                .isInstanceOf(RideAccessDeniedException.class);
    }

    @Test
    void theSameIdempotencyKeyReturnsTheSameRideWithoutCallingAnyone() {
        Ride first = startedRide();
        down = Dependency.AVAILABILITY;

        Ride again = service().start(withoutReservation("start"));

        assertThat(again.id()).isEqualTo(first.id());
        assertThat(published).hasSize(1);
    }

    @Test
    void theSameIdempotencyKeyForAnotherResourceIsAConflict() {
        startedRide();

        assertThatThrownBy(() -> service().start(new StartRideCommand(requester,
                new ResourceId(UUID.randomUUID()), Optional.empty(), "start")))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    // --- Finalizar ---

    @Test
    void finishesInAnAllowedZoneAndPublishesRideFinished() {
        Ride ride = startedRide();
        zones.put(destination, new ZoneInfo(destination, true));
        clock = Clock.fixed(NOW.plusSeconds(720), ZoneOffset.UTC);

        Ride finished = service().finish(ride.id(), destination, requester);

        assertThat(finished.status()).isEqualTo(RideStatus.FINISHED);
        assertThat(finished.durationSeconds()).contains(720L);
        assertThat(finished.preliminaryCost()).contains(new Money(new BigDecimal("2.40"), "EUR"));
        assertThat(rides.findById(ride.id()).orElseThrow().status()).isEqualTo(RideStatus.FINISHED);
        assertThat(published).extracting(RideEvent::type)
                .containsExactly(RideEvent.RIDE_STARTED, RideEvent.RIDE_FINISHED);
    }

    @Test
    void aZoneWhereParkingIsNotAllowedIs400() {
        Ride ride = startedRide();
        zones.put(destination, new ZoneInfo(destination, false));

        assertThatThrownBy(() -> service().finish(ride.id(), destination, requester))
                .isInstanceOf(ZoneNotAllowedException.class);
        assertThat(rides.findById(ride.id()).orElseThrow().status()).isEqualTo(RideStatus.IN_PROGRESS);
    }

    @Test
    void anUnknownZoneIs400() {
        Ride ride = startedRide();

        assertThatThrownBy(() -> service().finish(ride.id(), destination, requester))
                .isInstanceOf(ZoneNotAllowedException.class);
    }

    @Test
    void zonesDownIs503AndTheRideStaysInProgress() {
        Ride ride = startedRide();
        down = Dependency.ZONES;

        assertThatThrownBy(() -> service().finish(ride.id(), destination, requester))
                .isInstanceOf(DependencyUnreachableException.class)
                .extracting(e -> ((DependencyUnreachableException) e).code()).isEqualTo("ZONES_UNREACHABLE");
        assertThat(rides.findById(ride.id()).orElseThrow().status()).isEqualTo(RideStatus.IN_PROGRESS);
        assertThat(published).hasSize(1);
    }

    @Test
    void finishingAFinishedRideIs409EvenIfZonesIsDown() {
        Ride ride = startedRide();
        zones.put(destination, new ZoneInfo(destination, true));
        service().finish(ride.id(), destination, requester);
        down = Dependency.ZONES;

        assertThatThrownBy(() -> service().finish(ride.id(), destination, requester))
                .isInstanceOf(RideConflictException.class);
    }

    @Test
    void onlyTheOwnerFinishes() {
        Ride ride = startedRide();
        zones.put(destination, new ZoneInfo(destination, true));
        Requester admin = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.ADMIN));

        assertThatThrownBy(() -> service().finish(ride.id(), destination, admin))
                .isInstanceOf(RideAccessDeniedException.class);
    }

    @Test
    void finishingAnUnknownRideIs404() {
        assertThatThrownBy(() -> service().finish(new RideId(UUID.randomUUID()), destination, requester))
                .isInstanceOf(RideNotFoundException.class);
    }

    @Test
    void ifAnotherRequestFinishesFirstThisOneIsAConflict() {
        Ride ride = startedRide();
        zones.put(destination, new ZoneInfo(destination, true));
        rides.failNextUpdate = true;

        assertThatThrownBy(() -> service().finish(ride.id(), destination, requester))
                .isInstanceOf(RideConflictException.class);
        assertThat(published).hasSize(1);
    }

    // --- Consultar ---

    @Test
    void theOwnerAndAdminsCanReadARide() {
        Ride ride = startedRide();
        Requester admin = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.ADMIN));
        Requester stranger = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.USER));

        assertThat(service().get(ride.id(), requester).id()).isEqualTo(ride.id());
        assertThat(service().get(ride.id(), admin).id()).isEqualTo(ride.id());
        assertThatThrownBy(() -> service().get(ride.id(), stranger)).isInstanceOf(RideAccessDeniedException.class);
    }

    @Test
    void usersListOnlyTheirRidesAndAdminsListAll() {
        startedRide();
        UserId otherUser = new UserId(UUID.randomUUID());
        ResourceId otherResource = new ResourceId(UUID.randomUUID());
        resources.put(otherResource, new ResourceAvailability(true, origin));
        service().start(new StartRideCommand(new Requester(otherUser, Set.of(Role.USER)), otherResource,
                Optional.empty(), "other"));
        Requester admin = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.ADMIN));

        assertThat(service().list(Optional.empty(), new PageQuery(0, 20), requester).items())
                .extracting(Ride::userId).containsExactly(user);
        assertThat(service().list(Optional.empty(), new PageQuery(0, 20), admin).total()).isEqualTo(2);
        assertThatThrownBy(() -> service().list(Optional.empty(), new PageQuery(0, 20),
                new Requester(user, Set.of(Role.MAINTENANCE)))).isInstanceOf(RideAccessDeniedException.class);
    }

    /** Repositorio en memoria con las mismas restricciones únicas que la base. */
    private static final class InMemoryRides implements RideRepository {

        private final Map<RideId, Ride> all = new HashMap<>();
        private boolean failNextUpdate;

        @Override
        public boolean insertIfFree(Ride ride) {
            boolean busy = all.values().stream().anyMatch(r -> r.status() == RideStatus.IN_PROGRESS
                    && r.resourceId().equals(ride.resourceId()));
            boolean used = ride.reservationId().filter(this::existsForReservation).isPresent();
            if (busy || used) {
                return false;
            }
            all.put(ride.id(), ride);
            return true;
        }

        @Override
        public boolean existsForReservation(ReservationId reservation) {
            return all.values().stream().anyMatch(r -> r.reservationId().filter(reservation::equals).isPresent());
        }

        @Override
        public Optional<Ride> findById(RideId id) {
            // Copia, para que los cambios no guardados no se vean como guardados.
            return Optional.ofNullable(all.get(id)).map(InMemoryRides::copy);
        }

        @Override
        public boolean updateIfStatus(Ride ride, RideStatus expected) {
            if (failNextUpdate) {
                failNextUpdate = false;
                return false;
            }
            Ride stored = all.get(ride.id());
            if (stored == null || stored.status() != expected) {
                return false;
            }
            all.put(ride.id(), copy(ride));
            return true;
        }

        @Override
        public PageResult<Ride> find(Optional<UserId> user, Optional<RideStatus> status, PageQuery page) {
            List<Ride> matching = all.values().stream()
                    .filter(r -> user.map(r::isOwnedBy).orElse(true))
                    .filter(r -> status.map(s -> s == r.status()).orElse(true))
                    .sorted(Comparator.comparing(Ride::startedAt).reversed())
                    .toList();
            List<Ride> items = matching.stream().skip((long) page.page() * page.size()).limit(page.size()).toList();
            return new PageResult<>(items, page.page(), page.size(), matching.size());
        }

        private static Ride copy(Ride r) {
            return Ride.restore(r.id(), r.userId(), r.resourceId(), r.reservationId().orElse(null), r.originZone(),
                    r.startedAt(), r.status(), r.destinationZone().orElse(null), r.finishedAt().orElse(null),
                    r.durationSeconds().orElse(null), r.preliminaryCost().orElse(null));
        }
    }

    private static final class InMemoryKeys implements IdempotencyKeys {

        private final Map<String, RideId> keys = new HashMap<>();

        @Override
        public Optional<RideId> find(UserId user, String key) {
            return Optional.ofNullable(keys.get(user.value() + "/" + key));
        }

        @Override
        public boolean save(UserId user, String key, RideId ride) {
            return keys.putIfAbsent(user.value() + "/" + key, ride) == null;
        }
    }
}
