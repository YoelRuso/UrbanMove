package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.ZoneId;

import java.util.Objects;

/** Lo que Zonas dice de una zona: si se puede dejar el recurso en ella. */
public record ZoneInfo(ZoneId id, boolean parkingAllowed) {

    public ZoneInfo {
        Objects.requireNonNull(id, "id");
    }
}
