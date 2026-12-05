package com.urbanmove.rides.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador: Zona. */
public record ZoneId(UUID value) {

    public ZoneId {
        Objects.requireNonNull(value, "value");
    }
}
