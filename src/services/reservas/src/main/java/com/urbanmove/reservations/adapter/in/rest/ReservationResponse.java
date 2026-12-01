package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationStatus;

import java.time.Instant;
import java.util.UUID;

/** Representación de una reserva en la API (propuesta de API de Reservas). */
record ReservationResponse(UUID id, UUID userId, UUID resourceId, String zoneId, ReservationStatus status,
                           Instant createdAt, Instant expiresAt, Instant confirmedAt, Instant cancelledAt) {

    static ReservationResponse from(Reservation r) {
        return new ReservationResponse(r.id().value(), r.userId().value(), r.resourceId().value(),
                r.zone().value(), r.status(), r.createdAt(), r.expiresAt(),
                r.confirmedAt().orElse(null), r.cancelledAt().orElse(null));
    }
}
