package com.urbanmove.availability.application.port.in;

import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;

import java.util.Objects;
import java.util.Optional;

/** Filtros opcionales del listado de recursos reservables. */
public record ReservableFilter(Optional<ZoneId> zone, Optional<ResourceType> type) {

    public ReservableFilter {
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(type, "type");
    }

    public static ReservableFilter none() {
        return new ReservableFilter(Optional.empty(), Optional.empty());
    }
}
