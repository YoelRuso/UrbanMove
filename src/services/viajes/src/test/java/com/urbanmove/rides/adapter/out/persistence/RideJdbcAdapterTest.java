package com.urbanmove.rides.adapter.out.persistence;

import com.urbanmove.rides.TestcontainersConfiguration;
import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.Tariff;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba el adaptador JDBC y las restricciones de la base contra PostgreSQL real (Testcontainers). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class RideJdbcAdapterTest {

    private static final Instant START = Instant.parse("2026-12-02T09:03:30.123456Z");
    private static final Tariff TARIFF = new Tariff(new Money(new BigDecimal("0.20"), "EUR"));

    @Autowired
    RideJdbcAdapter rides;

    @Autowired
    JdbcClient jdbc;

    private final UserId user = new UserId(UUID.randomUUID());
    private final ZoneId origin = new ZoneId(UUID.randomUUID());

    @BeforeEach
    void empty() {
        jdbc.sql("DELETE FROM idempotency_key").update();
        jdbc.sql("DELETE FROM outbox").update();
        jdbc.sql("DELETE FROM ride").update();
    }

    private Ride ride(UserId owner, ResourceId resource, Optional<ReservationId> reservation, Instant startedAt) {
        return Ride.start(owner, resource, reservation, origin, startedAt);
    }

    @Test
    void savesAndLoadsAnInProgressRide() {
        Ride ride = ride(user, new ResourceId(UUID.randomUUID()), Optional.of(new ReservationId(UUID.randomUUID())),
                START);

        assertThat(rides.insertIfFree(ride)).isTrue();

        Ride loaded = rides.findById(ride.id()).orElseThrow();
        assertThat(loaded).usingRecursiveComparison().isEqualTo(ride);
    }

    @Test
    void savesTheFinishOnlyIfTheRideIsStillInProgress() {
        Ride ride = ride(user, new ResourceId(UUID.randomUUID()), Optional.empty(), START);
        rides.insertIfFree(ride);
        ride.finish(new ZoneId(UUID.randomUUID()), START.plusSeconds(720), TARIFF);

        assertThat(rides.updateIfStatus(ride, RideStatus.IN_PROGRESS)).isTrue();
        assertThat(rides.updateIfStatus(ride, RideStatus.IN_PROGRESS)).as("ya no está en curso").isFalse();

        Ride loaded = rides.findById(ride.id()).orElseThrow();
        assertThat(loaded).usingRecursiveComparison().isEqualTo(ride);
        assertThat(loaded.preliminaryCost()).contains(new Money(new BigDecimal("2.40"), "EUR"));
    }

    @Test
    void aResourceCannotHaveTwoRidesInProgress() {
        ResourceId resource = new ResourceId(UUID.randomUUID());
        Ride first = ride(user, resource, Optional.empty(), START);
        rides.insertIfFree(first);

        assertThat(rides.insertIfFree(ride(new UserId(UUID.randomUUID()), resource, Optional.empty(), START)))
                .isFalse();

        first.finish(new ZoneId(UUID.randomUUID()), START.plusSeconds(60), TARIFF);
        rides.updateIfStatus(first, RideStatus.IN_PROGRESS);
        assertThat(rides.insertIfFree(ride(user, resource, Optional.empty(), START.plusSeconds(120))))
                .as("terminado el primero, el recurso queda libre").isTrue();
    }

    @Test
    void aReservationCanOnlyStartOneRide() {
        ReservationId reservation = new ReservationId(UUID.randomUUID());
        rides.insertIfFree(ride(user, new ResourceId(UUID.randomUUID()), Optional.of(reservation), START));

        assertThat(rides.existsForReservation(reservation)).isTrue();
        assertThat(rides.existsForReservation(new ReservationId(UUID.randomUUID()))).isFalse();
        assertThat(rides.insertIfFree(ride(user, new ResourceId(UUID.randomUUID()), Optional.of(reservation), START)))
                .isFalse();
    }

    @Test
    void findsByUserAndStatusFromTheMostRecent() {
        Ride older = ride(user, new ResourceId(UUID.randomUUID()), Optional.empty(), START);
        Ride newer = ride(user, new ResourceId(UUID.randomUUID()), Optional.empty(), START.plusSeconds(60));
        Ride foreign = ride(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()), Optional.empty(), START);
        rides.insertIfFree(older);
        rides.insertIfFree(newer);
        rides.insertIfFree(foreign);
        older.finish(new ZoneId(UUID.randomUUID()), START.plusSeconds(30), TARIFF);
        rides.updateIfStatus(older, RideStatus.IN_PROGRESS);

        PageResult<Ride> mine = rides.find(Optional.of(user), Optional.empty(), new PageQuery(0, 20));
        assertThat(mine.items()).extracting(Ride::id).containsExactly(newer.id(), older.id());
        assertThat(mine.total()).isEqualTo(2);

        assertThat(rides.find(Optional.of(user), Optional.of(RideStatus.FINISHED), new PageQuery(0, 20)).items())
                .extracting(Ride::id).containsExactly(older.id());
        PageResult<Ride> secondPage = rides.find(Optional.empty(), Optional.empty(), new PageQuery(1, 2));
        assertThat(secondPage.items()).hasSize(1);
        assertThat(secondPage.total()).isEqualTo(3);
    }

    @Test
    void anUnknownRideIsEmpty() {
        assertThat(rides.findById(new RideId(UUID.randomUUID()))).isEmpty();
    }
}
