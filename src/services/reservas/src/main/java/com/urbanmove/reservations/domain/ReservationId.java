package com.urbanmove.reservations.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador de una reserva. */
public record ReservationId(UUID value) {

    public ReservationId {
        Objects.requireNonNull(value, "value");
    }

    public static ReservationId newId() {
        return new ReservationId(UUID.randomUUID());
    }
}
