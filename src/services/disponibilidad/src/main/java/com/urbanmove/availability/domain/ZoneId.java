package com.urbanmove.availability.domain;

import java.util.Objects;
import java.util.UUID;

/** Zona donde está el recurso. El catálogo de zonas es de otro servicio: aquí solo se guarda la referencia. */
public record ZoneId(UUID value) {

    public ZoneId {
        Objects.requireNonNull(value, "value");
    }
}
