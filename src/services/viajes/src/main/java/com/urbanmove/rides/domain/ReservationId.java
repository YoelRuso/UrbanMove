package com.urbanmove.rides.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador: Reserva. */
public record ReservationId(UUID value) {

    public ReservationId {
        Objects.requireNonNull(value, "value");
    }
}
