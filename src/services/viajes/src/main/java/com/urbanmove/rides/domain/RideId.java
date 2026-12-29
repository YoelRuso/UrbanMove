package com.urbanmove.rides.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador: Viaje. */
public record RideId(UUID value) {

    public RideId {
        Objects.requireNonNull(value, "value");
    }

    public static RideId newId() {
        return new RideId(UUID.randomUUID());
    }
}
