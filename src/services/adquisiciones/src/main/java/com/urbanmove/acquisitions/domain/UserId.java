package com.urbanmove.acquisitions.domain;

import java.util.Objects;
import java.util.UUID;

/** Identificador: Usuario. */
public record UserId(UUID value) {

    public UserId {
        Objects.requireNonNull(value, "value");
    }
}
