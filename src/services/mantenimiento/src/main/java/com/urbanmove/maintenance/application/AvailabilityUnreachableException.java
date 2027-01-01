package com.urbanmove.maintenance.application;

/** Disponibilidad no responde a tiempo o responde con un error. Sin su respuesta no se retira el recurso. */
public class AvailabilityUnreachableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AvailabilityUnreachableException(String message) {
        super(message);
    }

    public AvailabilityUnreachableException(String message, Throwable cause) {
        super(message, cause);
    }
}
