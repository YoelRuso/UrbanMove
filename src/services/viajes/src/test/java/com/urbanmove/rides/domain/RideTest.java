package com.urbanmove.rides.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RideTest {

    private static final Instant START = Instant.parse("2026-12-02T09:03:30Z");
    private static final Tariff TARIFF = new Tariff(new Money(new BigDecimal("0.20"), "EUR"));
    private static final ZoneId ORIGIN = new ZoneId(UUID.randomUUID());
    private static final ZoneId DESTINATION = new ZoneId(UUID.randomUUID());

    private Ride newRide(Optional<ReservationId> reservation) {
        return Ride.start(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()), reservation, ORIGIN,
                START);
    }

    @Test
    void startsInProgressWithoutFinishData() {
        Ride ride = newRide(Optional.empty());

        assertThat(ride.status()).isEqualTo(RideStatus.IN_PROGRESS);
        assertThat(ride.originZone()).isEqualTo(ORIGIN);
        assertThat(ride.startedAt()).isEqualTo(START);
        assertThat(ride.reservationId()).isEmpty();
        assertThat(ride.destinationZone()).isEmpty();
        assertThat(ride.finishedAt()).isEmpty();
        assertThat(ride.durationSeconds()).isEmpty();
        assertThat(ride.preliminaryCost()).isEmpty();
    }

    @Test
    void keepsTheReservationItStartedWith() {
        ReservationId reservation = new ReservationId(UUID.randomUUID());

        assertThat(newRide(Optional.of(reservation)).reservationId()).contains(reservation);
    }

    @Test
    void finishingComputesDurationAndCost() {
        Ride ride = newRide(Optional.empty());

        ride.finish(DESTINATION, START.plusSeconds(720), TARIFF);

        assertThat(ride.status()).isEqualTo(RideStatus.FINISHED);
        assertThat(ride.destinationZone()).contains(DESTINATION);
        assertThat(ride.finishedAt()).contains(START.plusSeconds(720));
        assertThat(ride.durationSeconds()).contains(720L);
        assertThat(ride.preliminaryCost()).contains(new Money(new BigDecimal("2.40"), "EUR"));
    }

    @Test
    void durationIsWholeSeconds() {
        Ride ride = newRide(Optional.empty());

        ride.finish(DESTINATION, START.plus(Duration.ofMillis(60_999)), TARIFF);

        assertThat(ride.durationSeconds()).contains(60L);
        assertThat(ride.preliminaryCost()).contains(new Money(new BigDecimal("0.20"), "EUR"));
    }

    @Test
    void aClockBehindTheStartGivesZeroDuration() {
        Ride ride = newRide(Optional.empty());

        ride.finish(DESTINATION, START.minusSeconds(5), TARIFF);

        assertThat(ride.durationSeconds()).contains(0L);
        assertThat(ride.preliminaryCost()).contains(new Money(BigDecimal.ZERO, "EUR"));
    }

    @Test
    void cannotFinishTwice() {
        Ride ride = newRide(Optional.empty());
        ride.finish(DESTINATION, START.plusSeconds(60), TARIFF);

        assertThatThrownBy(() -> ride.finish(DESTINATION, START.plusSeconds(120), TARIFF))
                .isInstanceOf(InvalidTransitionException.class);
        assertThat(ride.finishedAt()).contains(START.plusSeconds(60));
    }

    @Test
    void onlyTheOwnerOwnsIt() {
        UserId owner = new UserId(UUID.randomUUID());
        Ride ride = Ride.start(owner, new ResourceId(UUID.randomUUID()), Optional.empty(), ORIGIN, START);

        assertThat(ride.isOwnedBy(owner)).isTrue();
        assertThat(ride.isOwnedBy(new UserId(UUID.randomUUID()))).isFalse();
    }
}
