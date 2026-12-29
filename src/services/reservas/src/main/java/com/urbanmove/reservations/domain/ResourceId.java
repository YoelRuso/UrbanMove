package com.urbanmove.reservations.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador de un recurso (vehículo) cuyo dueño es otro servicio. Reservas solo guarda la referencia. */
public record ResourceId(UUID value) {

    public ResourceId {
        Objects.requireNonNull(value, "value");
    }
}
