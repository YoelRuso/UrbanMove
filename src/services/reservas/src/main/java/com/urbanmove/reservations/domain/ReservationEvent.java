package com.urbanmove.reservations.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Evento de dominio de una reserva. El sobre común y el payload de cada evento se definen en
 * docs/03-eventos; este registro solo lleva lo mínimo para guardarlo en el outbox.
 */
public record ReservationEvent(String type, ReservationId reservationId, Instant occurredAt) {

    /** Nombres candidatos del catálogo (§6). El productor de cada uno sigue pendiente de decisión. */
    public static final String VEHICLE_RESERVED = "VehicleReserved";
    public static final String RESERVATION_CANCELLED = "ReservationCancelled";

    public ReservationEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(reservationId, "reservationId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
