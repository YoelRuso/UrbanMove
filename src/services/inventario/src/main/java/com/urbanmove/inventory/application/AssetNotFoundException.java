package com.urbanmove.inventory.application;

import com.urbanmove.inventory.domain.ResourceId;

/** El activo no existe: no ha llegado su {@code VehiclePurchased}. */
public class AssetNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AssetNotFoundException(ResourceId id) {
        super("Asset " + id.value() + " not found");
    }
}
