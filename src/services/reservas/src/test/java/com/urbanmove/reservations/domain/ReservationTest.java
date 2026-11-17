package com.urbanmove.reservations.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReservationTest {

    private static final Instant NOW = Instant.parse("2026-11-17T10:00:00Z");
    private static final Duration VALIDITY = Duration.ofMinutes(15);

    private Reservation newReservation() {
        return Reservation.create(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()), NOW, VALIDITY);
    }

    @Test
    void newReservationIsCreatedAndExpiresAfterValidity() {
        Reservation reservation = newReservation();

        assertThat(reservation.status()).isEqualTo(ReservationStatus.CREATED);
        assertThat(reservation.expiresAt()).isEqualTo(NOW.plus(VALIDITY));
    }

    @Test
    void confirmsBeforeExpiring() {
        Reservation reservation = newReservation();

        reservation.confirm(NOW.plusSeconds(60));

        assertThat(reservation.status()).isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void cannotConfirmAnExpiredReservation() {
        Reservation reservation = newReservation();

        assertThatThrownBy(() -> reservation.confirm(NOW.plus(VALIDITY)))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void cannotCancelTwice() {
        Reservation reservation = newReservation();
        reservation.cancel();

        assertThatThrownBy(reservation::cancel).isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void expiresOnlyAfterTheDeadline() {
        Reservation reservation = newReservation();

        assertThatThrownBy(() -> reservation.expire(NOW.plusSeconds(60)))
                .isInstanceOf(InvalidTransitionException.class);

        reservation.expire(NOW.plus(VALIDITY));
        assertThat(reservation.status()).isEqualTo(ReservationStatus.EXPIRED);
    }
}
