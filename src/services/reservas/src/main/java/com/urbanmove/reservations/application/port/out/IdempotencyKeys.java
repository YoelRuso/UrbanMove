package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.UserId;

import java.util.Optional;

/** Puerto de salida: qué reserva creó cada {@code Idempotency-Key} de cada usuario. */
public interface IdempotencyKeys {

    Optional<ReservationId> find(UserId user, String key);

    /** Guarda la clave. Devuelve {@code false} si otra petición ya la había guardado. */
    boolean save(UserId user, String key, ReservationId reservation);
}
