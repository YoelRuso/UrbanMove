package com.urbanmove.reservations.domain;

/** La reserva no puede pasar al estado pedido desde su estado actual. */
public class InvalidTransitionException extends RuntimeException {

    public InvalidTransitionException(ReservationId id, ReservationStatus current, ReservationStatus target) {
        super("Reservation " + id.value() + " cannot move from " + current + " to " + target);
    }
}
