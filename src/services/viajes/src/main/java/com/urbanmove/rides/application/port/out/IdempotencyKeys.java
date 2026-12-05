package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.UserId;

import java.util.Optional;

/** Puerto de salida: qué viaje inició cada {@code Idempotency-Key} de cada usuario. */
public interface IdempotencyKeys {

    Optional<RideId> find(UserId user, String key);

    /** Guarda la clave. Devuelve {@code false} si otra petición ya la había guardado. */
    boolean save(UserId user, String key, RideId ride);
}
