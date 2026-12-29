package com.urbanmove.reservations.application;

/** Quien hace la petición no tiene el rol necesario o la reserva es de otro usuario. */
public class ReservationAccessDeniedException extends RuntimeException {

    public ReservationAccessDeniedException(String message) {
        super(message);
    }
}
