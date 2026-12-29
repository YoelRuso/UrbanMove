package com.urbanmove.availability.adapter.out.persistence;

import com.urbanmove.availability.application.port.out.ProcessedEvents;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** Adaptador de salida JDBC: tabla {@code processed_event}, en la misma transacción que el cambio de estado. */
@Component
class ProcessedEventJdbcAdapter implements ProcessedEvents {

    private final JdbcClient jdbc;

    ProcessedEventJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean markProcessed(UUID eventId, String eventType, Instant at) {
        // ON CONFLICT DO NOTHING: si otro consumidor trata el mismo evento a la vez, espera a que termine y
        // devuelve 0 filas sin abortar la transacción.
        return jdbc.sql("""
                        INSERT INTO processed_event (event_id, event_type, processed_at)
                        VALUES (:eventId, :eventType, :at)
                        ON CONFLICT DO NOTHING
                        """)
                .param("eventId", eventId)
                .param("eventType", eventType)
                .param("at", Timestamp.from(at))
                .update() == 1;
    }
}
