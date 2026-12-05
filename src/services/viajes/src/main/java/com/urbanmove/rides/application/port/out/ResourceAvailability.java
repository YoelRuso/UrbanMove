package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.ZoneId;

import java.util.Objects;

/** Lo que Disponibilidad dice de un recurso: si se puede usar ya y en qué zona está. */
public record ResourceAvailability(boolean reservable, ZoneId zone) {

    public ResourceAvailability {
        Objects.requireNonNull(zone, "zone");
    }
}
