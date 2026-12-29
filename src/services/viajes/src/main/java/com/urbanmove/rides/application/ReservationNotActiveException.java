package com.urbanmove.rides.application;

/** La reserva ya no retiene el recurso: cancelada, expirada, vencida o ya usada en otro viaje (409 {@code RESERVATION_NOT_ACTIVE}). */
public class ReservationNotActiveException extends RuntimeException {

    public ReservationNotActiveException(String message) {
        super(message);
    }
}
