package com.urbanmove.rides.application;

/** Otra petición cambió el viaje a la vez; esta no se guarda (409 {@code INVALID_STATE}). */
public class RideConflictException extends RuntimeException {

    public RideConflictException(String message) {
        super(message);
    }
}
