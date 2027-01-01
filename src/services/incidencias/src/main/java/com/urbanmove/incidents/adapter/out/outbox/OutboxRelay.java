package com.urbanmove.incidents.adapter.out.outbox;

import com.urbanmove.incidents.config.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Relay del outbox transaccional (ADR 0002): lee los eventos pendientes y los envía al bus.
 *
 * <ul>
 *   <li>Cada fila se marca con {@code published_at} en cuanto se publica. Si el bus falla, se para el lote y
 *       las filas que quedan se reintentan en la siguiente pasada: no se pierde ningún evento.</li>
 *   <li>{@code FOR UPDATE SKIP LOCKED} reparte las filas entre réplicas: dos instancias del servicio no
 *       publican la misma fila a la vez (§7.2).</li>
 *   <li>Entrega al menos una vez: si el proceso cae entre publicar y confirmar, el evento se publica de
 *       nuevo y los consumidores lo descartan por su {@code eventId}.</li>
 * </ul>
 */
@Component
@ConditionalOnBooleanProperty(name = "urbanmove.outbox.relay.enabled", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger LOG = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final BusPublisher bus;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int batchSize;

    OutboxRelay(JdbcClient jdbc, BusPublisher bus, PlatformTransactionManager txManager, Clock clock,
                @Value("${urbanmove.outbox.relay.batch-size:100}") int batchSize) {
        this.jdbc = jdbc;
        this.bus = bus;
        this.tx = new TransactionTemplate(txManager);
        this.clock = clock;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${urbanmove.outbox.relay.interval:1s}")
    void scheduledRelay() {
        try {
            relayPending();
        } catch (RuntimeException e) {
            // La base no responde, por ejemplo. Se reintenta en la siguiente pasada.
            if (LOG.isWarnEnabled()) {
                LOG.warn("Outbox relay failed: {}", e.getMessage());
            }
        }
    }

    /** Publica un lote de eventos pendientes, en el orden en que ocurrieron. Devuelve cuántos ha publicado. */
    public int relayPending() {
        Integer published = tx.execute(status -> {
            List<Pending> pending = jdbc.sql("""
                            SELECT id, type, envelope::text AS envelope,
                                   envelope ->> 'correlationId' AS correlation_id
                              FROM outbox
                             WHERE published_at IS NULL
                             ORDER BY occurred_at, id
                             LIMIT :limit
                               FOR UPDATE SKIP LOCKED
                            """)
                    .param("limit", batchSize)
                    .query((rs, row) -> new Pending(rs.getObject("id", UUID.class), rs.getString("type"),
                            rs.getString("envelope"), rs.getString("correlation_id")))
                    .list();
            int count = 0;
            for (Pending event : pending) {
                // Con la correlación de la petición que lo originó, para seguir el caso entre servicios.
                try (var ignored = MDC.putCloseable(CorrelationId.MDC_KEY, event.correlationId())) {
                    bus.publish(event.type(), event.envelope());
                    LOG.info("Published {} {}", event.type(), event.id());
                } catch (RuntimeException e) {
                    // Al llegar aquí el MDC ya está limpio.
                    LOG.warn("Could not publish {} {} of {}, will retry: {}", event.type(), event.id(),
                            event.correlationId(), e.getMessage());
                    break;
                }
                jdbc.sql("UPDATE outbox SET published_at = :now WHERE id = :id")
                        .param("now", Timestamp.from(clock.instant()))
                        .param("id", event.id())
                        .update();
                count++;
            }
            return count;
        });
        return published == null ? 0 : published;
    }

    private record Pending(UUID id, String type, String envelope, String correlationId) {
    }
}
