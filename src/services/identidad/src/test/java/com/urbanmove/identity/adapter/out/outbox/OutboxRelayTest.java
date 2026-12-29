package com.urbanmove.identity.adapter.out.outbox;

import com.urbanmove.identity.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba el relay contra PostgreSQL real (Testcontainers) con un bus falso en lugar de SNS. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-05T18:00:00Z");

    @Autowired
    JdbcClient jdbc;

    @Autowired
    PlatformTransactionManager txManager;

    private final List<String> sent = new ArrayList<>();
    /** Si no es nulo, el bus falla al publicar este tipo de evento. */
    private String failOn;

    private final BusPublisher bus = (type, envelope) -> {
        if (type.equals(failOn)) {
            throw new IllegalStateException("SNS unavailable");
        }
        synchronized (sent) {
            sent.add(type + " " + envelope);
        }
    };

    @BeforeEach
    void emptyOutbox() {
        jdbc.sql("DELETE FROM outbox").update();
    }

    private OutboxRelay relay(int batchSize) {
        return new OutboxRelay(jdbc, bus, txManager, Clock.fixed(NOW, ZoneOffset.UTC), batchSize);
    }

    private UUID pending(String type, Instant occurredAt) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO outbox (id, type, aggregate_id, occurred_at, correlation_id, schema_version, envelope)
                        VALUES (:id, :type, :aggregate, :occurredAt, :correlation, 1, CAST(:envelope AS JSONB))
                        """)
                .param("id", id)
                .param("type", type)
                .param("aggregate", UUID.randomUUID())
                .param("occurredAt", Timestamp.from(occurredAt))
                .param("correlation", UUID.randomUUID())
                .param("envelope", "{\"eventId\":\"" + id + "\",\"eventType\":\"" + type + "\"}")
                .update();
        return id;
    }

    private Instant publishedAt(UUID id) {
        return jdbc.sql("SELECT published_at FROM outbox WHERE id = :id").param("id", id)
                .query((rs, row) -> java.util.Optional.ofNullable(rs.getTimestamp("published_at")))
                .single().map(Timestamp::toInstant).orElse(null);
    }

    @Test
    void publishesPendingEventsInOrderAndMarksThem() {
        UUID second = pending("OtherEvent", NOW.minusSeconds(10));
        UUID first = pending("UserRegistered", NOW.minusSeconds(20));

        assertThat(relay(100).relayPending()).isEqualTo(2);

        assertThat(sent).hasSize(2);
        assertThat(sent.get(0)).startsWith("UserRegistered ").contains(first.toString());
        assertThat(sent.get(1)).startsWith("OtherEvent ").contains(second.toString());
        assertThat(publishedAt(first)).isEqualTo(NOW);
        assertThat(publishedAt(second)).isEqualTo(NOW);
        assertThat(relay(100).relayPending()).as("nada pendiente").isZero();
    }

    @Test
    void sendsTheStoredEnvelopeUnchanged() {
        UUID id = pending("UserRegistered", NOW);

        relay(100).relayPending();

        String stored = jdbc.sql("SELECT envelope::text FROM outbox WHERE id = :id").param("id", id)
                .query(String.class).single();
        assertThat(sent).containsExactly("UserRegistered " + stored);
    }

    @Test
    void stopsAtTheFirstFailureAndRetriesTheRestLater() {
        UUID ok = pending("UserRegistered", NOW.minusSeconds(30));
        UUID failing = pending("OtherEvent", NOW.minusSeconds(20));
        UUID after = pending("UserRegistered", NOW.minusSeconds(10));
        failOn = "OtherEvent";

        assertThat(relay(100).relayPending()).isEqualTo(1);
        assertThat(publishedAt(ok)).isNotNull();
        assertThat(publishedAt(failing)).isNull();
        assertThat(publishedAt(after)).as("no se adelanta al que falló").isNull();

        failOn = null;
        assertThat(relay(100).relayPending()).isEqualTo(2);
        assertThat(publishedAt(failing)).isNotNull();
        assertThat(publishedAt(after)).isNotNull();
    }

    @Test
    void publishesInBatches() {
        for (int i = 0; i < 5; i++) {
            pending("UserRegistered", NOW.minusSeconds(i));
        }

        assertThat(relay(2).relayPending()).isEqualTo(2);
        assertThat(relay(2).relayPending()).isEqualTo(2);
        assertThat(relay(2).relayPending()).isEqualTo(1);
    }

    @Test
    void twoReplicasDoNotPublishTheSameRow() throws Exception {
        UUID id = pending("UserRegistered", NOW);
        CountDownLatch rowLocked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        // La primera réplica bloquea la fila y se queda dentro de su transacción hasta que se le dice.
        BusPublisher slowBus = (type, envelope) -> {
            rowLocked.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            bus.publish(type, envelope);
        };
        OutboxRelay replicaA = new OutboxRelay(jdbc, slowBus, txManager, Clock.fixed(NOW, ZoneOffset.UTC), 100);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> fromA = executor.submit(replicaA::relayPending);
            assertThat(rowLocked.await(10, TimeUnit.SECONDS)).isTrue();

            assertThat(relay(100).relayPending()).as("la réplica B salta la fila bloqueada").isZero();

            release.countDown();
            assertThat(fromA.get(10, TimeUnit.SECONDS)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
        assertThat(sent).hasSize(1);
        assertThat(publishedAt(id)).isNotNull();
    }
}
