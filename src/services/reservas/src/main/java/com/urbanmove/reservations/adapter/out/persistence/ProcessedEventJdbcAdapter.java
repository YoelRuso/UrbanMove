package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.application.port.out.ProcessedEvents;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** Adaptador de salida JDBC de la tabla {@code processed_event}. */
@Component
class ProcessedEventJdbcAdapter implements ProcessedEvents {

    private final JdbcClient jdbc;

    ProcessedEventJdbcAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean markProcessed(UUID eventId, String eventType, Instant at) {
        // ON CONFLICT DO NOTHING: un repetido devuelve 0 filas sin abortar la transacción.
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
