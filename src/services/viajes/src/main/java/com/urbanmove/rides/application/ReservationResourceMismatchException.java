package com.urbanmove.rides.application;

/** La reserva es de otro recurso que el pedido (400 {@code RESERVATION_RESOURCE_MISMATCH}). */
public class ReservationResourceMismatchException extends RuntimeException {

    public ReservationResourceMismatchException(String message) {
        super(message);
    }
}
