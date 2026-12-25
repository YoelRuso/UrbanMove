package com.urbanmove.reservations.application;

import com.urbanmove.reservations.domain.ReservationId;

/** No existe ninguna reserva con ese identificador. */
public class ReservationNotFoundException extends RuntimeException {

    public ReservationNotFoundException(ReservationId id) {
        super("Reservation " + id.value() + " not found");
    }
}
