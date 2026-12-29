package com.urbanmove.availability.application;

import com.urbanmove.availability.domain.ResourceId;

/** El recurso no existe en Disponibilidad: no ha llegado su {@code VehiclePurchased}. */
public class ResourceNotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ResourceNotFoundException(ResourceId id) {
        super("Resource " + id.value() + " not found");
    }
}
