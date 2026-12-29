package com.urbanmove.reservations.adapter.out.outbox;

import com.urbanmove.reservations.domain.ReservationEvent;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mensaje que se publica en el bus: el sobre común con el payload de cada evento
 * (src/contracts/events/*.v1.json). Añadir un campo al payload no cambia la versión; quitarlo o cambiarlo sí.
 */
record EventEnvelope(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, String source,
                     UUID correlationId, Map<String, Object> payload) {

    static final String SOURCE = "reservas";
    static final int SCHEMA_VERSION = 1;

    static EventEnvelope of(ReservationEvent event, UUID eventId, UUID correlationId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reservationId", event.reservationId().value());
        payload.put("userId", event.userId().value());
        payload.put("resourceId", event.resourceId().value());
        payload.put("zoneId", event.zone().value());
        if (ReservationEvent.VEHICLE_RESERVED.equals(event.type())) {
            payload.put("expiresAt", event.expiresAt());
        }
        return new EventEnvelope(eventId, event.type(), SCHEMA_VERSION, event.occurredAt(), SOURCE,
                correlationId, payload);
    }
}
