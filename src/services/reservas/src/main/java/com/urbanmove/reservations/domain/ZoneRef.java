package com.urbanmove.reservations.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Referencia a la zona donde está el recurso al reservar. Su dueño es otro servicio; Reservas solo guarda
 * el identificador (UUID, como todos los identificadores acordados).
 */
public record ZoneRef(UUID value) {

    public ZoneRef {
        Objects.requireNonNull(value, "value");
    }
}
