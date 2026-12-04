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
        return Reservation.create(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()),
                new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888")), NOW, VALIDITY);
    }

    @Test
    void newReservationIsCreatedAndExpiresAfterValidity() {
        Reservation reservation = newReservation();

        assertThat(reservation.status()).isEqualTo(ReservationStatus.CREATED);
        assertThat(reservation.status().isActive()).isTrue();
        assertThat(reservation.expiresAt()).isEqualTo(NOW.plus(VALIDITY));
        assertThat(reservation.confirmedAt()).isEmpty();
    }

    @Test
    void confirmsBeforeExpiringAndRecordsWhen() {
        Reservation reservation = newReservation();

        reservation.confirm(NOW.plusSeconds(60));

        assertThat(reservation.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(reservation.confirmedAt()).contains(NOW.plusSeconds(60));
    }

    @Test
    void cannotConfirmAnOverdueReservation() {
        Reservation reservation = newReservation();

        assertThatThrownBy(() -> reservation.confirm(NOW.plus(VALIDITY)))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void cancelsCreatedOrConfirmedReservations() {
        Reservation created = newReservation();
        Reservation confirmed = newReservation();
        confirmed.confirm(NOW);

        created.cancel(NOW.plusSeconds(1));
        confirmed.cancel(NOW.plus(VALIDITY).plusSeconds(1));

        assertThat(created.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(created.cancelledAt()).contains(NOW.plusSeconds(1));
        assertThat(confirmed.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(confirmed.status().isActive()).isFalse();
    }

    @Test
    void cannotCancelTwice() {
        Reservation reservation = newReservation();
        reservation.cancel(NOW);

        assertThatThrownBy(() -> reservation.cancel(NOW)).isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void cannotCancelAnOverdueCreatedReservation() {
        Reservation reservation = newReservation();

        assertThatThrownBy(() -> reservation.cancel(NOW.plus(VALIDITY)))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void expiresOnlyAfterTheDeadline() {
        Reservation reservation = newReservation();

        assertThatThrownBy(() -> reservation.expire(NOW.plusSeconds(60)))
                .isInstanceOf(InvalidTransitionException.class);

        reservation.expire(NOW.plus(VALIDITY));
        assertThat(reservation.status()).isEqualTo(ReservationStatus.EXPIRED);
    }

    @Test
    void confirmedReservationsDoNotExpire() {
        Reservation reservation = newReservation();
        reservation.confirm(NOW);

        assertThatThrownBy(() -> reservation.expire(NOW.plus(VALIDITY)))
                .isInstanceOf(InvalidTransitionException.class);
    }
}
