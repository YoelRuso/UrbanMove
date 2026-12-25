package com.urbanmove.inventory.application.port.in;

import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;

/** Casos de uso de lectura. No hay altas por API: llegan por el evento {@code VehiclePurchased}. */
public interface AssetQueries {

    /** Activos filtrados por tipo y estado administrativo. Roles {@code MAINTENANCE} y {@code ADMIN}. */
    PageResult<Asset> list(AssetFilter filter, PageQuery page, Requester requester);

    /** Un activo. Roles {@code MAINTENANCE} y {@code ADMIN}. */
    Asset get(ResourceId id, Requester requester);
}
