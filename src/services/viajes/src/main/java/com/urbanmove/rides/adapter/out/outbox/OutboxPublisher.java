package com.urbanmove.rides.adapter.out.outbox;

import com.urbanmove.rides.application.port.out.EventPublisher;
import com.urbanmove.rides.config.CorrelationId;
import com.urbanmove.rides.domain.RideEvent;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.util.UUID;

/**
 * Adaptador de salida: escribe el evento, ya con el sobre común, en la tabla {@code outbox} dentro de la
 * misma transacción que el cambio del viaje. Así no se pierde un evento si el bus no está disponible. El
 * {@code correlationId} es el de la petición en curso.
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
    public void publish(RideEvent event) {
        EventEnvelope envelope = EventEnvelope.of(event, UUID.randomUUID(), CorrelationId.currentOrNew());
        jdbc.sql("""
                        INSERT INTO outbox (id, type, ride_id, occurred_at, correlation_id, schema_version, envelope)
                        VALUES (:id, :type, :ride, :occurredAt, :correlationId, :schemaVersion, CAST(:envelope AS JSONB))
                        """)
                .param("id", envelope.eventId())
                .param("type", event.type())
                .param("ride", event.ride().id().value())
                .param("occurredAt", Timestamp.from(event.occurredAt()))
                .param("correlationId", envelope.correlationId())
                .param("schemaVersion", envelope.schemaVersion())
                .param("envelope", json.writeValueAsString(envelope))
                .update();
    }
}
