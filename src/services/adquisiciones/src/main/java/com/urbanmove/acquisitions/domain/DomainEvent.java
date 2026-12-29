package com.urbanmove.acquisitions.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Hecho de dominio ya ocurrido, listo para anunciarse a los demás servicios.
 *
 * @param type        nombre del catálogo de eventos (docs/03-eventos/README.md)
 * @param aggregateId identificador de la entidad que lo provoca
 * @param payload     contenido propio del evento, con los nombres de campo de su contrato
 */
public record DomainEvent(String type, UUID aggregateId, Instant occurredAt, Map<String, Object> payload) {

    public DomainEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        payload = Collections.unmodifiableMap(new LinkedHashMap<>(payload));
    }
}
