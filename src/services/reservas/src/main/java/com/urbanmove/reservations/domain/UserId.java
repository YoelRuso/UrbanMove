package com.urbanmove.reservations.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador del usuario que hace la reserva. Su dueño es otro servicio. */
public record UserId(UUID value) {

    public UserId {
        Objects.requireNonNull(value, "value");
    }
}
