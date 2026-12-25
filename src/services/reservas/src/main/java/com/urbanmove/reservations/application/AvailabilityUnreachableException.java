package com.urbanmove.reservations.application;

/** Disponibilidad no responde a tiempo o responde con un error. Sin su respuesta no se reserva. */
public class AvailabilityUnreachableException extends RuntimeException {

    public AvailabilityUnreachableException(String message) {
        super(message);
    }

    public AvailabilityUnreachableException(String message, Throwable cause) {
        super(message, cause);
    }
}
