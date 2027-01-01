package com.urbanmove.availability.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Transiciones de docs/01-arquitectura/estados-recurso.md. */
class ResourceTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant T1 = T0.plusSeconds(60);
    private static final ZoneId ORIGIN = new ZoneId(UUID.randomUUID());

    private final Resource resource = Resource.purchased(new ResourceId(UUID.randomUUID()), ResourceType.BIKE, ORIGIN, T0);

    @Test
    void aPurchasedResourceIsAvailableInItsInitialZone() {
        assertThat(resource.state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(resource.isReservable()).isTrue();
        assertThat(resource.zone()).isEqualTo(ORIGIN);
        assertThat(resource.updatedAt()).isEqualTo(T0);
    }

    @Test
    void reserveThenCancelOrExpireReturnsToAvailable() {
        resource.reserve(T1);
        assertThat(resource.state()).isEqualTo(ResourceState.RESERVED);
        assertThat(resource.isReservable()).isFalse();
        assertThat(resource.updatedAt()).isEqualTo(T1);

        resource.releaseReservation("ReservationExpired", T1);
        assertThat(resource.state()).isEqualTo(ResourceState.AVAILABLE);
    }

    @Test
    void aRideStartsWithOrWithoutReservation() {
        resource.startRide(T1);
        assertThat(resource.state()).isEqualTo(ResourceState.IN_USE);

        Resource reserved = Resource.purchased(new ResourceId(UUID.randomUUID()), ResourceType.SCOOTER, ORIGIN, T0);
        reserved.reserve(T0);
        reserved.startRide(T1);
        assertThat(reserved.state()).isEqualTo(ResourceState.IN_USE);
    }

    @Test
    void finishingARideLeavesTheResourceAvailableInTheDestinationZone() {
        ZoneId destination = new ZoneId(UUID.randomUUID());
        resource.startRide(T0);

        resource.finishRide(destination, T1);

        assertThat(resource.state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(resource.zone()).isEqualTo(destination);
    }

    @Test
    void rejectsTransitionsThatTheLifecycleDoesNotAllow() {
        resource.reserve(T0);

        assertThatThrownBy(() -> resource.reserve(T1)).isInstanceOf(InvalidTransitionException.class)
                .hasMessageContaining("VehicleReserved").hasMessageContaining("RESERVED");
        assertThatThrownBy(() -> resource.finishRide(ORIGIN, T1)).isInstanceOf(InvalidTransitionException.class);

        resource.startRide(T1);
        assertThatThrownBy(() -> resource.releaseReservation("ReservationCancelled", T1))
                .isInstanceOf(InvalidTransitionException.class);
        assertThatThrownBy(() -> resource.startRide(T1)).isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void aRejectedTransitionDoesNotChangeTheResource() {
        assertThatThrownBy(() -> resource.finishRide(new ZoneId(UUID.randomUUID()), T1))
                .isInstanceOf(InvalidTransitionException.class);

        assertThat(resource.state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(resource.zone()).isEqualTo(ORIGIN);
        assertThat(resource.updatedAt()).isEqualTo(T0);
    }

    private static Resource in(ResourceState state) {
        return Resource.restore(new ResourceId(UUID.randomUUID()), ResourceType.BIKE, ORIGIN, state, 1, T0,
                state == ResourceState.LOW_BATTERY ? T0 : null);
    }

    @ParameterizedTest
    @CsvSource({"RECHARGE, CHARGING", "REPAIR, REPAIRING", "INSPECTION, REPAIRING"})
    void goesThroughTheWorkshopAndComesBackInTheZoneWhereItIsLeft(MaintenanceTaskType task, ResourceState working) {
        ZoneId destination = new ZoneId(UUID.randomUUID());

        assertThat(resource.withdraw(T1)).isTrue();
        assertThat(resource.state()).isEqualTo(ResourceState.WITHDRAWN);
        assertThat(resource.isReservable()).isFalse();
        resource.startMaintenanceTask(task, T1);
        assertThat(resource.state()).isEqualTo(working);
        resource.finishMaintenanceTask(T1);
        assertThat(resource.state()).isEqualTo(ResourceState.READY_FOR_SERVICE);
        resource.startMaintenanceTask(MaintenanceTaskType.INSPECTION, T1);
        resource.finishMaintenanceTask(T1);
        resource.returnToService(destination, T1);

        assertThat(resource.state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(resource.zone()).isEqualTo(destination);
    }

    @ParameterizedTest
    @EnumSource(names = {"AVAILABLE", "LOW_BATTERY", "RESERVED"})
    void canBeWithdrawnFromTheStreet(ResourceState state) {
        Resource inStreet = in(state);
        inStreet.withdraw(T1);
        assertThat(inStreet.state()).isEqualTo(ResourceState.WITHDRAWN);
    }

    @ParameterizedTest
    @EnumSource(mode = Mode.EXCLUDE, names = {"AVAILABLE", "LOW_BATTERY", "RESERVED"})
    void cannotBeWithdrawnFromOtherStates(ResourceState state) {
        assertThatThrownBy(() -> in(state).withdraw(T1)).isInstanceOf(InvalidTransitionException.class);
    }

    @ParameterizedTest
    @EnumSource(names = {"WITHDRAWN", "CHARGING", "REPAIRING", "READY_FOR_SERVICE"})
    void theEndOfAReservationDoesNotTakeItOutOfTheWorkshop(ResourceState state) {
        Resource inWorkshop = in(state);

        assertThat(inWorkshop.releaseReservation("ReservationExpired", T1)).isFalse();

        assertThat(inWorkshop.state()).isEqualTo(state);
        assertThat(inWorkshop.updatedAt()).isEqualTo(T0);
    }

    @Test
    void lowBatteryTakesItOffTheStreetUntilTheOrderIsCancelled() {
        assertThat(resource.reportLowBattery(T0, T1)).isTrue();
        assertThat(resource.state()).isEqualTo(ResourceState.LOW_BATTERY);
        assertThat(resource.isReservable()).isFalse();

        assertThat(resource.cancelMaintenance(T1, T1)).isTrue();
        assertThat(resource.state()).isEqualTo(ResourceState.AVAILABLE);
    }

    @Test
    void aLateCancellationOfAPreviousOrderKeepsTheLowBattery() {
        resource.reportLowBattery(T1, T1);

        assertThat(resource.cancelMaintenance(T0, T1)).isFalse();
        assertThat(resource.cancelMaintenance(T1, T1)).as("el aviso lo provocó esa cancelación").isFalse();
        assertThat(resource.state()).isEqualTo(ResourceState.LOW_BATTERY);

        assertThat(resource.cancelMaintenance(T1.plusSeconds(1), T1)).isTrue();
    }

    @Test
    void aNewerWarningOutdatesTheCancellationOfThePreviousOrder() {
        Instant t2 = T1.plusSeconds(60);
        resource.reportLowBattery(T0, T0);

        assertThat(resource.reportLowBattery(t2, t2)).isTrue();
        assertThat(resource.reportLowBattery(T1, t2)).as("un aviso más antiguo no cambia nada").isFalse();
        assertThat(resource.cancelMaintenance(T1, t2)).isFalse();

        assertThat(resource.state()).isEqualTo(ResourceState.LOW_BATTERY);
        assertThat(resource.lowBatteryAt()).contains(t2);
    }

    @Test
    void lowBatteryDuringARideIsRejectedSoItIsRetriedWhenTheRideEnds() {
        assertThatThrownBy(() -> in(ResourceState.IN_USE).reportLowBattery(T0, T1))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @ParameterizedTest
    @EnumSource(mode = Mode.EXCLUDE, names = {"AVAILABLE", "IN_USE"})
    void lowBatteryIsIgnoredInOtherStates(ResourceState state) {
        Resource other = in(state);
        assertThat(other.reportLowBattery(T0, T1)).isFalse();
        assertThat(other.state()).isEqualTo(state);
    }

    @ParameterizedTest
    @EnumSource(mode = Mode.EXCLUDE, names = "LOW_BATTERY")
    void cancellingAnOrderIsIgnoredIfTheBatteryIsNotLow(ResourceState state) {
        Resource other = in(state);
        assertThat(other.cancelMaintenance(T1, T1)).isFalse();
        assertThat(other.state()).isEqualTo(state);
    }

    @ParameterizedTest
    @EnumSource(names = {"AVAILABLE", "RESERVED", "LOW_BATTERY"})
    void relocatingOnlyChangesTheZone(ResourceState state) {
        ZoneId destination = new ZoneId(UUID.randomUUID());
        Resource moved = in(state);

        assertThat(moved.relocate(destination, T1)).isTrue();

        assertThat(moved.state()).isEqualTo(state);
        assertThat(moved.zone()).isEqualTo(destination);
    }

    @Test
    void rejectsWorkshopStepsOutOfOrder() {
        assertThatThrownBy(() -> resource.startMaintenanceTask(MaintenanceTaskType.REPAIR, T1))
                .isInstanceOf(InvalidTransitionException.class);
        assertThatThrownBy(() -> resource.finishMaintenanceTask(T1)).isInstanceOf(InvalidTransitionException.class);
        resource.withdraw(T1);
        assertThatThrownBy(() -> resource.returnToService(new ZoneId(UUID.randomUUID()), T1))
                .isInstanceOf(InvalidTransitionException.class);
        assertThatThrownBy(() -> resource.relocate(new ZoneId(UUID.randomUUID()), T1))
                .isInstanceOf(InvalidTransitionException.class);
        assertThat(resource.zone()).isEqualTo(ORIGIN);
    }
}
