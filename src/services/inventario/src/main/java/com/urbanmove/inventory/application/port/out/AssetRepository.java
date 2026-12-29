package com.urbanmove.inventory.application.port.out;

import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;

import java.util.Optional;

/** Puerto de salida: dónde se guardan los activos. */
public interface AssetRepository {

    Optional<Asset> findById(ResourceId id);

    /** @return {@code false} si ya existía un activo con ese id */
    boolean insert(Asset asset);

    /** Activos que cumplen el filtro, en orden estable para paginar. */
    PageResult<Asset> find(AssetFilter filter, PageQuery page);
}
