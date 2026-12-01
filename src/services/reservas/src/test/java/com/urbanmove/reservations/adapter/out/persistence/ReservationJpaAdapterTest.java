package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.TestcontainersConfiguration;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Guarda y recupera una reserva contra PostgreSQL real (Testcontainers) con el esquema de Flyway. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReservationJpaAdapterTest {

    @Autowired
    ReservationRepository repository;

    @Test
    void savesAndLoadsReservation() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Reservation reservation = Reservation.create(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()),
                now, Duration.ofMinutes(15));
        reservation.confirm(now);

        repository.save(reservation);

        Reservation loaded = repository.findById(reservation.id()).orElseThrow();
        assertThat(loaded.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(loaded.resourceId()).isEqualTo(reservation.resourceId());
        assertThat(loaded.expiresAt()).isEqualTo(reservation.expiresAt());
    }
}
