package com.urbanmove.rides.application.port.out;

/** Estados de la reserva según Reservas (docs/01-arquitectura/estado-y-reservas.md). */
public enum ReservationState {
    CREATED,
    CONFIRMED,
    CANCELLED,
    EXPIRED,
    USED
}
