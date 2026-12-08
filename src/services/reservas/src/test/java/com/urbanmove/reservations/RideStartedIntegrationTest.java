package com.urbanmove.reservations;

import com.urbanmove.reservations.application.ReservationConflictException;
import com.urbanmove.reservations.application.port.in.RideEventHandler;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.domain.InvalidTransitionException;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RideStarted contra PostgreSQL real: estado, repetidos y vuelta atrás si se rechaza. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RideStartedIntegrationTest {

    @Autowired
    RideEventHandler rides;

    @Autowired
    ReservationRepository reservations;

    private Reservation reserve() {
        Reservation reservation = Reservation.create(new UserId(UUID.randomUUID()),
                new ResourceId(UUID.randomUUID()), new ZoneRef(UUID.randomUUID()),
                Instant.now().truncatedTo(ChronoUnit.MICROS), Duration.ofMinutes(15));
        assertThat(reservations.insertIfResourceFree(reservation)).isTrue();
        return reservation;
    }

    private ReservationStatus statusOf(ReservationId id) {
        return reservations.findById(id).orElseThrow().status();
    }

    @Test
    void marksTheReservationAsUsedOnceAndFreesTheResource() {
        Reservation reservation = reserve();
        UUID eventId = UUID.randomUUID();

        assertThat(rides.rideStarted(eventId, reservation.id(), reservation.resourceId())).isTrue();
        assertThat(rides.rideStarted(eventId, reservation.id(), reservation.resourceId())).isFalse();

        assertThat(statusOf(reservation.id())).isEqualTo(ReservationStatus.USED);
        Reservation next = Reservation.create(new UserId(UUID.randomUUID()), reservation.resourceId(),
                reservation.zone(), Instant.now(), Duration.ofMinutes(15));
        assertThat(reservations.insertIfResourceFree(next)).isTrue();
    }

    @Test
    void rejectsAnotherResourceWithoutMarkingTheEvent() {
        Reservation reservation = reserve();
        UUID eventId = UUID.randomUUID();

        assertThatThrownBy(() -> rides.rideStarted(eventId, reservation.id(), new ResourceId(UUID.randomUUID())))
                .isInstanceOf(ReservationConflictException.class);

        assertThat(statusOf(reservation.id())).isEqualTo(ReservationStatus.CREATED);
        // El rechazo deshizo la marca: el reintento del mismo evento se vuelve a tratar.
        assertThat(rides.rideStarted(eventId, reservation.id(), reservation.resourceId())).isTrue();
    }

    @Test
    void rejectsAReservationThatIsNoLongerActive() {
        Reservation reservation = reserve();
        reservation.cancel(Instant.now());
        reservations.updateIfStatus(reservation, ReservationStatus.CREATED);

        assertThatThrownBy(() -> rides.rideStarted(UUID.randomUUID(), reservation.id(), reservation.resourceId()))
                .isInstanceOf(InvalidTransitionException.class);
        assertThat(statusOf(reservation.id())).isEqualTo(ReservationStatus.CANCELLED);
    }
}
