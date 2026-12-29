package com.urbanmove.relocation.adapter.in.events;

import com.urbanmove.relocation.application.port.in.DemandHotspotDetected;
import com.urbanmove.relocation.domain.ResourceType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.UUID;

/** Solo se leen los campos necesarios para decidir si hay que abrir una orden. */
class EventTranslator {

    static final int SUPPORTED_SCHEMA_VERSION = 1;

    private final JsonMapper json;

    EventTranslator(JsonMapper json) {
        this.json = json;
    }

    record Translated(String eventType, UUID eventId, Optional<UUID> correlationId,
                      Optional<DemandHotspotDetected> event) {
    }

    Translated translate(String message) {
        JsonNode root;
        try {
            root = json.readTree(message);
        } catch (JacksonException e) {
            throw new UnsupportedEventException("Message is not valid JSON", e);
        }
        String type = text(root, "eventType");
        UUID eventId = uuid(root, "eventId");
        Optional<UUID> correlationId = optionalUuid(root, "correlationId");
        if (!DemandHotspotDetected.EVENT_TYPE.equals(type)) {
            return new Translated(type, eventId, correlationId, Optional.empty());
        }
        JsonNode version = root.path("schemaVersion");
        if (!version.isIntegralNumber() || version.asLong() != SUPPORTED_SCHEMA_VERSION) {
            throw new UnsupportedEventException(type + " has unsupported schemaVersion " + version);
        }
        JsonNode payload = root.path("payload");
        if (!payload.isObject()) {
            throw new UnsupportedEventException(type + " has no payload object");
        }
        DemandHotspotDetected event = new DemandHotspotDetected(eventId, uuid(payload, "zoneId"),
                resourceType(payload), optionalUuid(payload, "suggestedFromZoneId"), quantity(payload));
        return new Translated(type, eventId, correlationId, Optional.of(event));
    }

    private static Optional<Integer> quantity(JsonNode payload) {
        if (!payload.hasNonNull("suggestedQuantity")) {
            return Optional.empty();
        }
        JsonNode value = payload.get("suggestedQuantity");
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.asInt() < 1) {
            throw new UnsupportedEventException("suggestedQuantity must be a positive integer");
        }
        return Optional.of(value.asInt());
    }

    private static Optional<ResourceType> resourceType(JsonNode payload) {
        if (!payload.hasNonNull("resourceType")) {
            return Optional.empty();
        }
        String value = text(payload, "resourceType");
        try {
            return Optional.of(ResourceType.valueOf(value));
        } catch (IllegalArgumentException e) {
            throw new UnsupportedEventException("Unknown resourceType " + value, e);
        }
    }

    private static Optional<UUID> optionalUuid(JsonNode node, String field) {
        return node.hasNonNull(field) ? Optional.of(uuid(node, field)) : Optional.empty();
    }

    private static UUID uuid(JsonNode node, String field) {
        try {
            return UUID.fromString(text(node, field));
        } catch (IllegalArgumentException e) {
            throw new UnsupportedEventException(field + " is not a UUID", e);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString()) {
            throw new UnsupportedEventException("Missing or non-text field " + field);
        }
        return value.asString();
    }
}
