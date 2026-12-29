package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.TestcontainersConfiguration;
import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.domain.Reservation;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba el adaptador JPA contra PostgreSQL real (Testcontainers) con el esquema de Flyway. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ReservationJpaAdapterTest {

    private static final Duration VALIDITY = Duration.ofMinutes(15);

    @Autowired
    ReservationRepository repository;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    private Reservation newReservation(UserId user, ResourceId resource) {
        return Reservation.create(user, resource, new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888")), now, VALIDITY);
    }

    @Test
    void savesAndLoadsReservationWithConditionalUpdates() {
        Reservation reservation = newReservation(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()));
        assertThat(repository.insertIfResourceFree(reservation)).isTrue();

        reservation.confirm(now);
        assertThat(repository.updateIfStatus(reservation, ReservationStatus.CREATED)).isTrue();
        // Una segunda operación que aún creía la reserva en CREATED no la pisa.
        assertThat(repository.updateIfStatus(reservation, ReservationStatus.CREATED)).isFalse();

        Reservation loaded = repository.findById(reservation.id()).orElseThrow();
        assertThat(loaded.status()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThat(loaded.zone()).isEqualTo(new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888")));
        assertThat(loaded.confirmedAt()).contains(now);
        assertThat(loaded.expiresAt()).isEqualTo(reservation.expiresAt());
    }

    @Test
    void databaseRejectsASecondActiveReservationForTheSameResource() {
        ResourceId resource = new ResourceId(UUID.randomUUID());
        Reservation first = newReservation(new UserId(UUID.randomUUID()), resource);
        Reservation second = newReservation(new UserId(UUID.randomUUID()), resource);

        assertThat(repository.insertIfResourceFree(first)).isTrue();
        assertThat(repository.insertIfResourceFree(second)).isFalse();
        assertThat(repository.findById(second.id())).isEmpty();

        first.cancel(now);
        repository.updateIfStatus(first, ReservationStatus.CREATED);
        assertThat(repository.insertIfResourceFree(second)).isTrue();
    }

    @Test
    void findsDueReservationsAndFiltersByUser() {
        UserId user = new UserId(UUID.randomUUID());
        Reservation reservation = newReservation(user, new ResourceId(UUID.randomUUID()));
        repository.insertIfResourceFree(reservation);

        assertThat(repository.findDueForExpiration(now.plus(VALIDITY).minusSeconds(1), 100))
                .noneMatch(r -> r.id().equals(reservation.id()));
        assertThat(repository.findDueForExpiration(now.plus(VALIDITY), 100))
                .anyMatch(r -> r.id().equals(reservation.id()));

        var page = repository.find(Optional.of(user), Optional.of(ReservationStatus.CREATED), new PageQuery(0, 10));
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).extracting(Reservation::id).containsExactly(reservation.id());
    }
}
