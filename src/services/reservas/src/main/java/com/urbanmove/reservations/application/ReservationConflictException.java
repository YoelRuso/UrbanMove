package com.urbanmove.reservations.application;

import com.urbanmove.reservations.domain.ReservationId;

/** Otra operación cambió la reserva a la vez (por ejemplo, confirmar mientras se expira). */
public class ReservationConflictException extends RuntimeException {

    public ReservationConflictException(ReservationId id) {
        super("Reservation " + id.value() + " was modified concurrently");
    }
}
