package com.urbanmove.acquisitions.adapter.out.outbox;

import com.urbanmove.acquisitions.domain.DomainEvent;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Mensaje que se publica en el bus: el sobre común (docs/03-eventos/contratos-de-eventos.md) y el payload. */
record EventEnvelope(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, String source,
                     UUID correlationId, Map<String, Object> payload) {

    static final String SOURCE = "adquisiciones";
    static final int SCHEMA_VERSION = 1;

    static EventEnvelope of(DomainEvent event, UUID eventId, UUID correlationId) {
        return new EventEnvelope(eventId, event.type(), SCHEMA_VERSION, event.occurredAt(), SOURCE, correlationId,
                event.payload());
    }
}
