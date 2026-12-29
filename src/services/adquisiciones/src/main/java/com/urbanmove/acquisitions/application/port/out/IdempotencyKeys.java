package com.urbanmove.acquisitions.application.port.out;

import com.urbanmove.acquisitions.domain.UserId;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: qué entidad creó cada {@code Idempotency-Key} de cada usuario. */
public interface IdempotencyKeys {

    Optional<UUID> find(UserId user, String key);

    /** Guarda la clave. Devuelve {@code false} si otra petición ya la había guardado. */
    boolean save(UserId user, String key, UUID createdId);
}
