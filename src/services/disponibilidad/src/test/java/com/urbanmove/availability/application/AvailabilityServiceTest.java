package com.urbanmove.availability.application;

import com.urbanmove.availability.application.port.in.EventOutcome;
import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.Requester;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.in.ResourceEvent;
import com.urbanmove.availability.application.port.in.Role;
import com.urbanmove.availability.domain.InvalidTransitionException;
import com.urbanmove.availability.domain.MaintenanceTaskType;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceState;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AvailabilityServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ZoneId ZONE = new ZoneId(UUID.randomUUID());
    private static final Requester USER = new Requester(UUID.randomUUID(), Set.of(Role.USER));
    private static final Requester SYSTEM = new Requester(UUID.randomUUID(), Set.of(Role.SYSTEM));
    private static final Requester MAINTENANCE = new Requester(UUID.randomUUID(), Set.of(Role.MAINTENANCE));
    private static final Requester ADMIN = new Requester(UUID.randomUUID(), Set.of(Role.ADMIN));
    private static final Requester NOBODY = new Requester(UUID.randomUUID(), Set.of());

    private final InMemoryResources store = new InMemoryResources();
    private final AvailabilityService service = new AvailabilityService(store, store, Clock.fixed(NOW, ZoneOffset.UTC));
    private final ResourceId bike = new ResourceId(UUID.randomUUID());

    private void purchase(ResourceId id, ResourceType type, ZoneId zone) {
        service.handle(new ResourceEvent.VehiclePurchased(UUID.randomUUID(), id, type, zone));
    }

    @Test
    void followsTheUserFlowFromPurchaseToEndOfRide() {
        ZoneId destination = new ZoneId(UUID.randomUUID());
        purchase(bike, ResourceType.BIKE, ZONE);
        assertThat(service.get(bike, SYSTEM).state()).isEqualTo(ResourceState.AVAILABLE);

        service.handle(new ResourceEvent.VehicleReserved(UUID.randomUUID(), bike));
        assertThat(service.get(bike, SYSTEM).isReservable()).isFalse();

        service.handle(new ResourceEvent.RideStarted(UUID.randomUUID(), bike));
        assertThat(service.get(bike, USER).state()).isEqualTo(ResourceState.IN_USE);

        service.handle(new ResourceEvent.RideFinished(UUID.randomUUID(), bike, destination));
        Resource finished = service.get(bike, USER);
        assertThat(finished.state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(finished.zone()).isEqualTo(destination);
        assertThat(finished.updatedAt()).isEqualTo(NOW);
    }

    @Test
    void cancelledAndExpiredReservationsReleaseTheResource() {
        purchase(bike, ResourceType.BIKE, ZONE);
        service.handle(new ResourceEvent.VehicleReserved(UUID.randomUUID(), bike));
        service.handle(new ResourceEvent.ReservationCancelled(UUID.randomUUID(), bike));
        assertThat(service.get(bike, USER).isReservable()).isTrue();

        service.handle(new ResourceEvent.VehicleReserved(UUID.randomUUID(), bike));
        service.handle(new ResourceEvent.ReservationExpired(UUID.randomUUID(), bike));
        assertThat(service.get(bike, USER).isReservable()).isTrue();
    }

    @Test
    void aResourceWithdrawnWhileReservedStaysInTheWorkshopWhenTheReservationExpires() {
        ZoneId destination = new ZoneId(UUID.randomUUID());
        purchase(bike, ResourceType.BIKE, ZONE);
        service.handle(new ResourceEvent.VehicleReserved(UUID.randomUUID(), bike));
        service.handle(new ResourceEvent.VehicleWithdrawnForMaintenance(UUID.randomUUID(), bike));

        ResourceEvent expired = new ResourceEvent.ReservationExpired(UUID.randomUUID(), bike);
        assertThat(service.handle(expired)).isEqualTo(EventOutcome.IGNORED);
        assertThat(service.handle(expired)).as("ignorado una vez, no se vuelve a tratar")
                .isEqualTo(EventOutcome.DUPLICATE);
        assertThat(service.get(bike, USER).state()).isEqualTo(ResourceState.WITHDRAWN);

        service.handle(new ResourceEvent.MaintenanceTaskStarted(UUID.randomUUID(), bike, MaintenanceTaskType.REPAIR));
        service.handle(new ResourceEvent.MaintenanceTaskFinished(UUID.randomUUID(), bike));
        service.handle(new ResourceEvent.VehicleReturnedToService(UUID.randomUUID(), bike, destination));
        assertThat(service.get(bike, USER).isReservable()).isTrue();
        assertThat(service.get(bike, USER).zone()).isEqualTo(destination);
    }

    @Test
    void lowBatteryStopsBeingReservableUntilTheOrderIsCancelled() {
        purchase(bike, ResourceType.BIKE, ZONE);
        service.handle(new ResourceEvent.VehicleBatteryLow(UUID.randomUUID(), bike, NOW));
        assertThat(service.listReservable(ReservableFilter.none(), new PageQuery(0, 20), USER).items()).isEmpty();

        service.handle(new ResourceEvent.VehicleRelocated(UUID.randomUUID(), bike, ZONE));
        assertThat(service.handle(new ResourceEvent.MaintenanceOrderCancelled(UUID.randomUUID(), bike,
                NOW.minusSeconds(1)))).as("de una orden anterior").isEqualTo(EventOutcome.IGNORED);
        service.handle(new ResourceEvent.MaintenanceOrderCancelled(UUID.randomUUID(), bike, NOW.plusSeconds(1)));
        assertThat(service.get(bike, USER).isReservable()).isTrue();
    }

    @Test
    void aRepeatedEventIsDiscardedWithoutApplyingItTwice() {
        purchase(bike, ResourceType.BIKE, ZONE);
        ResourceEvent reserved = new ResourceEvent.VehicleReserved(UUID.randomUUID(), bike);

        assertThat(service.handle(reserved)).isEqualTo(EventOutcome.APPLIED);
        // Aplicarlo otra vez fallaría (RESERVED a RESERVED); al ser repetido, se descarta sin error.
        assertThat(service.handle(reserved)).isEqualTo(EventOutcome.DUPLICATE);
        assertThat(service.get(bike, USER).state()).isEqualTo(ResourceState.RESERVED);
    }

    @Test
    void anInvalidTransitionIsRejected() {
        purchase(bike, ResourceType.BIKE, ZONE);

        assertThatThrownBy(() -> service.handle(new ResourceEvent.RideFinished(UUID.randomUUID(), bike, ZONE)))
                .isInstanceOf(InvalidTransitionException.class);
        assertThat(service.get(bike, USER).state()).isEqualTo(ResourceState.AVAILABLE);
    }

    @Test
    void aSecondPurchaseOfTheSameResourceIsRejected() {
        purchase(bike, ResourceType.BIKE, ZONE);

        assertThatThrownBy(() -> purchase(bike, ResourceType.BIKE, ZONE))
                .isInstanceOf(InvalidTransitionException.class).hasMessageContaining("VehiclePurchased");
    }

    @Test
    void anEventForAnUnknownResourceIsRejected() {
        UUID eventId = UUID.randomUUID();

        assertThatThrownBy(() -> service.handle(new ResourceEvent.VehicleReserved(eventId, bike)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void aConcurrentChangeIsReportedSoTheMessageIsRetried() {
        purchase(bike, ResourceType.BIKE, ZONE);
        store.simulateConcurrentChange = true;

        assertThatThrownBy(() -> service.handle(new ResourceEvent.VehicleReserved(UUID.randomUUID(), bike)))
                .isInstanceOf(ConcurrentResourceUpdateException.class);
    }

    @Test
    void listsOnlyReservableResourcesWithOptionalFilters() {
        ZoneId other = new ZoneId(UUID.randomUUID());
        ResourceId scooter = new ResourceId(UUID.randomUUID());
        ResourceId elsewhere = new ResourceId(UUID.randomUUID());
        purchase(bike, ResourceType.BIKE, ZONE);
        purchase(scooter, ResourceType.SCOOTER, ZONE);
        purchase(elsewhere, ResourceType.BIKE, other);
        service.handle(new ResourceEvent.VehicleReserved(UUID.randomUUID(), scooter));

        PageResult<Resource> all = service.listReservable(ReservableFilter.none(), new PageQuery(0, 20), USER);
        assertThat(all.items()).extracting(Resource::id).containsExactlyInAnyOrder(bike, elsewhere);
        assertThat(all.total()).isEqualTo(2);

        PageResult<Resource> inZone = service.listReservable(
                new ReservableFilter(Optional.of(ZONE), Optional.of(ResourceType.BIKE)), new PageQuery(0, 20), USER);
        assertThat(inZone.items()).extracting(Resource::id).containsExactly(bike);
    }

    @Test
    void checksRolesAndMissingResources() {
        assertThatThrownBy(() -> service.listReservable(ReservableFilter.none(), new PageQuery(0, 20), SYSTEM))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.listReservable(ReservableFilter.none(), new PageQuery(0, 20), MAINTENANCE))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.get(bike, NOBODY)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.get(bike, USER)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void maintenanceAndAdminCanReadTheStateOfAResource() {
        purchase(bike, ResourceType.BIKE, ZONE);

        assertThat(service.get(bike, MAINTENANCE).state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(service.get(bike, ADMIN).state()).isEqualTo(ResourceState.AVAILABLE);
    }
}
