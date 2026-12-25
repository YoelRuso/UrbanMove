package com.urbanmove.availability.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador del recurso de movilidad. Lo asigna Adquisiciones al publicar {@code VehiclePurchased}. */
public record ResourceId(UUID value) {

    public ResourceId {
        Objects.requireNonNull(value, "value");
    }
}
