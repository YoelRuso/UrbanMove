package com.urbanmove.rides.application;

/** El recurso no se puede usar ahora: no es reservable o ya tiene un viaje en curso (409 {@code RESOURCE_UNAVAILABLE}). */
public class ResourceUnavailableException extends RuntimeException {

    public ResourceUnavailableException(String message) {
        super(message);
    }
}
