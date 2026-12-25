package com.urbanmove.rides.adapter.out.outbox;

import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideEvent;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mensaje que se publica en el bus: el sobre común con el payload de cada evento
 * (src/contracts/events/RideStarted.v1.json y RideFinished.v1.json). Añadir un campo al payload no cambia
 * la versión; quitarlo o cambiarlo sí.
 */
record EventEnvelope(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, String source,
                     UUID correlationId, Map<String, Object> payload) {

    static final String SOURCE = "viajes";
    static final int SCHEMA_VERSION = 1;

    static EventEnvelope of(RideEvent event, UUID eventId, UUID correlationId) {
        Ride ride = event.ride();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("rideId", ride.id().value());
        payload.put("userId", ride.userId().value());
        payload.put("resourceId", ride.resourceId().value());
        if (RideEvent.RIDE_STARTED.equals(event.type())) {
            // Obligatorio en el contrato: null si el viaje empezó sin reserva.
            payload.put("reservationId", ride.reservationId().map(ReservationId::value).orElse(null));
            payload.put("originZoneId", ride.originZone().value());
        } else {
            Money cost = ride.preliminaryCost().orElseThrow();
            payload.put("originZoneId", ride.originZone().value());
            payload.put("destinationZoneId", ride.destinationZone().orElseThrow().value());
            payload.put("durationSeconds", ride.durationSeconds().orElseThrow());
            payload.put("preliminaryCost", Map.of("amount", cost.amount(), "currency", cost.currency()));
        }
        return new EventEnvelope(eventId, event.type(), SCHEMA_VERSION, event.occurredAt(), SOURCE, correlationId,
                payload);
    }
}
