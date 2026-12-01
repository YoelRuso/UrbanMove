package com.urbanmove.reservations.application;

import com.urbanmove.reservations.domain.ResourceId;

/** El recurso no existe para Disponibilidad, no es reservable o ya tiene una reserva activa. */
public class ResourceUnavailableException extends RuntimeException {

    public ResourceUnavailableException(ResourceId resourceId) {
        super("Resource " + resourceId.value() + " is not available");
    }
}
