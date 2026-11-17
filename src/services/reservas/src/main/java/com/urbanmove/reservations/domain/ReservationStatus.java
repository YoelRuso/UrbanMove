package com.urbanmove.reservations.domain;

/**
 * Estados de una reserva, tomados de la ficha (docs/02-servicios/reservas.md, §3): creada,
 * confirmada, cancelada y expirada. Los estados formales y sus transiciones siguen pendientes de decisión.
 */
public enum ReservationStatus {
    CREATED,
    CONFIRMED,
    CANCELLED,
    EXPIRED
}
