package com.urbanmove.reservations.domain;

import java.util.Objects;

/**
 * Referencia a la zona donde está el recurso al reservar. Su dueño es otro servicio y el formato del
 * identificador no está decidido, así que Reservas lo guarda como texto opaco.
 */
public record ZoneRef(String value) {

    public ZoneRef {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("zone reference must not be blank");
        }
    }
}
