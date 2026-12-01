package com.urbanmove.reservations.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Evento de dominio de una reserva. El sobre común y el payload de cada evento se definen en
 * docs/03-eventos; este registro solo lleva lo mínimo para guardarlo en el outbox.
 */
public record ReservationEvent(String type, ReservationId reservationId, Instant occurredAt) {

    /** Nombres del catálogo (§6) que publica Reservas según la propuesta de contratos. */
    public static final String VEHICLE_RESERVED = "VehicleReserved";
    public static final String RESERVATION_CANCELLED = "ReservationCancelled";
    public static final String RESERVATION_EXPIRED = "ReservationExpired";

    public ReservationEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(reservationId, "reservationId");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
