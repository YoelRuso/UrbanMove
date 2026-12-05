package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.domain.ZoneRef;

import java.util.Objects;

/** Lo que Reservas necesita saber de Disponibilidad sobre un recurso. */
public record ResourceAvailability(boolean reservable, ZoneRef zone) {

    public ResourceAvailability {
        Objects.requireNonNull(zone, "zone");
    }
}
