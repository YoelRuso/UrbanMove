package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.application.port.out.IdempotencyKeys;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.UserId;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

/** Adaptador de salida: tabla {@code idempotency_key}, en la misma transacción que la reserva. */
@Component
class IdempotencyKeyJdbcAdapter implements IdempotencyKeys {

    private final JdbcClient jdbc;
    private final Clock clock;

    IdempotencyKeyJdbcAdapter(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<ReservationId> find(UserId user, String key) {
        return jdbc.sql("SELECT reservation_id FROM idempotency_key WHERE user_id = :user AND idem_key = :key")
                .param("user", user.value())
                .param("key", key)
                .query(UUID.class)
                .optional()
                .map(ReservationId::new);
    }

    @Override
    public boolean save(UserId user, String key, ReservationId reservation) {
        // ON CONFLICT DO NOTHING: si otra petición guardó la misma clave a la vez, devuelve 0 filas sin
        // abortar la transacción, y la aplicación la deshace con un error controlado.
        return jdbc.sql("""
                        INSERT INTO idempotency_key (user_id, idem_key, reservation_id, created_at)
                        VALUES (:user, :key, :reservation, :createdAt)
                        ON CONFLICT DO NOTHING
                        """)
                .param("user", user.value())
                .param("key", key)
                .param("reservation", reservation.value())
                .param("createdAt", java.sql.Timestamp.from(clock.instant()))
                .update() == 1;
    }
}
