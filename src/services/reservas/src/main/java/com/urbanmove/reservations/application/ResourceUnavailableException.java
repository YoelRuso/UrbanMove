package com.urbanmove.reservations.application;

import com.urbanmove.reservations.domain.ResourceId;

/** El recurso no se ha podido tomar (ya reservado o no reservable). */
public class ResourceUnavailableException extends RuntimeException {

    public ResourceUnavailableException(ResourceId resourceId) {
        super("Resource " + resourceId.value() + " is not available");
    }
}
