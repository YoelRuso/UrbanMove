package com.urbanmove.reservations.domain;

/**
 * Estados de una reserva según la propuesta de Joel (docs/01-arquitectura/estado-y-reservas-propuesto.md).
 * Una reserva está activa en {@link #CREATED} y {@link #CONFIRMED}. El estado {@code USED} de la
 * propuesta se añadirá con el consumidor de {@code RideStarted}.
 */
public enum ReservationStatus {
    CREATED,
    CONFIRMED,
    CANCELLED,
    EXPIRED;

    /** Una reserva activa retiene el recurso: no puede haber dos activas para el mismo recurso. */
    public boolean isActive() {
        return this == CREATED || this == CONFIRMED;
    }
}
