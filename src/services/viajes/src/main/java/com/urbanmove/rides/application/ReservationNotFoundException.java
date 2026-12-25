package com.urbanmove.rides.application;

/** La reserva con la que se quiere iniciar el viaje no existe (404). */
public class ReservationNotFoundException extends RuntimeException {

    public ReservationNotFoundException(String message) {
        super(message);
    }
}
