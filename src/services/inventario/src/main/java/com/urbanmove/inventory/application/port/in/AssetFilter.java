package com.urbanmove.inventory.application.port.in;

import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.ResourceType;

import java.util.Objects;
import java.util.Optional;

/** Filtros opcionales del listado de activos. */
public record AssetFilter(Optional<ResourceType> type, Optional<AdministrativeStatus> status) {

    public AssetFilter {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
    }

    public static AssetFilter none() {
        return new AssetFilter(Optional.empty(), Optional.empty());
    }
}
