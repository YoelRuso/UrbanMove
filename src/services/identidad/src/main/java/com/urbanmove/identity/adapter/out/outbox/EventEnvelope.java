package com.urbanmove.identity.adapter.out.outbox;

import com.urbanmove.identity.domain.Role;
import com.urbanmove.identity.domain.UserRegistered;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Mensaje que se publica en el bus: el sobre común con el payload de
 * src/contracts/events/UserRegistered.v1.json. Lleva solo identificadores: ni el correo ni ningún otro dato
 * personal salen de Identidad.
 */
record EventEnvelope(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, String source,
                     UUID correlationId, Map<String, Object> payload) {

    static final String SOURCE = "identidad";
    static final int SCHEMA_VERSION = 1;

    static EventEnvelope of(UserRegistered event, UUID eventId, UUID correlationId) {
        // El alta crea siempre un único rol; el contrato lo lleva en singular.
        Role role = event.account().roles().iterator().next();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", event.account().id());
        payload.put("role", role);
        return new EventEnvelope(eventId, UserRegistered.EVENT_TYPE, SCHEMA_VERSION, event.occurredAt(), SOURCE,
                correlationId, payload);
    }
}
