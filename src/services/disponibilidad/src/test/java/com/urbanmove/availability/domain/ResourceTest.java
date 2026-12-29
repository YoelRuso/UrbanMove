package com.urbanmove.availability.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Transiciones del primer corte (docs/01-arquitectura/estado-y-reservas.md). */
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
}
