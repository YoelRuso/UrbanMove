package com.urbanmove.reservations.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Evento de dominio de una reserva. Lleva los datos de la reserva que necesita el payload de cada evento;
 * el sobre común lo pone el adaptador del outbox (docs/03-eventos/contratos-de-eventos.md).
 */
public record ReservationEvent(String type, ReservationId reservationId, UserId userId, ResourceId resourceId,
                               ZoneRef zone, Instant expiresAt, Instant occurredAt) {

    /** Nombres del catálogo (§6) que publica Reservas (docs/03-eventos/contratos-de-eventos.md). */
    public static final String VEHICLE_RESERVED = "VehicleReserved";
    public static final String RESERVATION_CANCELLED = "ReservationCancelled";
    public static final String RESERVATION_EXPIRED = "ReservationExpired";

    public ReservationEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(reservationId, "reservationId");
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(expiresAt, "expiresAt");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }

    public static ReservationEvent of(String type, Reservation reservation, Instant occurredAt) {
        return new ReservationEvent(type, reservation.id(), reservation.userId(), reservation.resourceId(),
                reservation.zone(), reservation.expiresAt(), occurredAt);
    }
}
