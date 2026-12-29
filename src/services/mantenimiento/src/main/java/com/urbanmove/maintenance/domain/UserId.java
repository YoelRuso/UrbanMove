package com.urbanmove.maintenance.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador: Usuario. */
public record UserId(UUID value) {

    public UserId {
        Objects.requireNonNull(value, "value");
    }
}
