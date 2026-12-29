package com.urbanmove.rides.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador: Recurso (bicicleta o patinete). */
public record ResourceId(UUID value) {

    public ResourceId {
        Objects.requireNonNull(value, "value");
    }
}
