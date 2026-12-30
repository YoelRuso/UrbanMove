package com.urbanmove.acquisitions.adapter.out.persistence;

import com.urbanmove.acquisitions.application.port.out.IdempotencyKeys;
import com.urbanmove.acquisitions.domain.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/** Adaptador de salida: tabla {@code idempotency_key}, en la misma transacción que lo que se crea. */
@Component
class IdempotencyKeyJdbcAdapter implements IdempotencyKeys {

    private final JdbcClient jdbc;
    private final Clock clock;

    IdempotencyKeyJdbcAdapter(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<UUID> find(UserId user, String key) {
        return jdbc.sql("SELECT created_id FROM idempotency_key WHERE user_id = :user AND idem_key = :key")
                .param("user", user.value())
                .param("key", key)
                .query(UUID.class)
                .optional();
    }

    @Override
    public boolean save(UserId user, String key, UUID createdId) {
        // ON CONFLICT DO NOTHING: si otra petición guardó la misma clave a la vez, devuelve 0 filas sin
        // abortar la transacción, y la aplicación la deshace con un error controlado.
        return jdbc.sql("""
                        INSERT INTO idempotency_key (user_id, idem_key, created_id, created_at)
                        VALUES (:user, :key, :createdId, :createdAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("user", user.value())
                .param("key", key)
                .param("createdId", createdId)
                .param("createdAt", Timestamp.from(clock.instant()))
                .update() == 1;
    }
}
