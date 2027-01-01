package com.urbanmove.acquisitions.adapter.out.outbox;

import com.urbanmove.acquisitions.application.port.out.EventPublisher;
import com.urbanmove.acquisitions.config.CorrelationId;
import com.urbanmove.acquisitions.domain.DomainEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.util.UUID;

/**
 * Adaptador de salida: escribe el evento, ya con el sobre común, en la tabla {@code outbox} dentro de la misma
 * transacción que el cambio. Así no se pierde un evento si el bus no está disponible.
 *
 * <p>{@link OutboxRelay} lee el outbox y envía {@code envelope} a SNS.
 */
@Component
class OutboxPublisher implements EventPublisher {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    OutboxPublisher(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void publish(DomainEvent event) {
        EventEnvelope envelope = EventEnvelope.of(event, UUID.randomUUID(), CorrelationId.currentOrNew());
        jdbc.sql("""
                        INSERT INTO outbox (id, type, aggregate_id, occurred_at, correlation_id, schema_version, envelope)
                        VALUES (:id, :type, :aggregate, :occurredAt, :correlationId, :schemaVersion,
                                CAST(:envelope AS JSONB))
                        """)
                .param("id", envelope.eventId())
                .param("type", envelope.eventType())
                .param("aggregate", event.aggregateId())
                .param("occurredAt", Timestamp.from(event.occurredAt()))
                .param("correlationId", envelope.correlationId())
                .param("schemaVersion", envelope.schemaVersion())
                .param("envelope", json.writeValueAsString(envelope))
                .update();
    }
}
