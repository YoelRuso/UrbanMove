package com.urbanmove.inventory.adapter.in.events;

import com.urbanmove.inventory.application.port.in.VehiclePurchased;
import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;

/**
 * Traduce un mensaje con el sobre común (src/contracts/events/envelope.v1.json) al evento de la aplicación.
 * Lee solo los campos que necesita e ignora el resto, como pide el versionado acordado.
 */
class EventTranslator {

    static final int SUPPORTED_SCHEMA_VERSION = 1;

    private final JsonMapper json;

    EventTranslator(JsonMapper json) {
        this.json = json;
    }

    /** Sobre leído del mensaje: lo necesario para la correlación y los logs, más el evento si se trata. */
    record Translated(String eventType, UUID eventId, Optional<UUID> correlationId,
                      Optional<VehiclePurchased> event) {
    }

    Translated translate(String message) {
        JsonNode root;
        try {
            root = json.readTree(message);
        } catch (JacksonException e) {
            throw new UnsupportedEventException("Message is not valid JSON", e);
        }
        String eventType = text(root, "eventType");
        UUID eventId = uuid(root, "eventId");
        Optional<UUID> correlationId = root.hasNonNull("correlationId")
                ? Optional.of(uuid(root, "correlationId")) : Optional.empty();
        int version = root.path("schemaVersion").asInt(-1);
        if (version != SUPPORTED_SCHEMA_VERSION) {
            throw new UnsupportedEventException(eventType + " has unsupported schemaVersion " + version);
        }
        JsonNode payload = root.path("payload");
        if (!payload.isObject()) {
            throw new UnsupportedEventException(eventType + " has no payload object");
        }
        // Inventario solo consume VehiclePurchased (ficha, §6). Cualquier otro se ignora sin error.
        Optional<VehiclePurchased> event = VehiclePurchased.EVENT_TYPE.equals(eventType)
                ? Optional.of(purchased(eventId, payload)) : Optional.empty();
        return new Translated(eventType, eventId, correlationId, event);
    }

    private static VehiclePurchased purchased(UUID eventId, JsonNode p) {
        String model = text(p, "model");
        if (model.isBlank()) {
            throw new UnsupportedEventException("model must not be blank");
        }
        return new VehiclePurchased(eventId, new ResourceId(uuid(p, "resourceId")), resourceType(p), model,
                instant(p, "purchasedAt"));
    }

    private static ResourceType resourceType(JsonNode payload) {
        String value = text(payload, "resourceType");
        try {
            return ResourceType.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new UnsupportedEventException("Unknown resourceType " + value, e);
        }
    }

    private static Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new UnsupportedEventException(field + " is not an ISO-8601 instant", e);
        }
    }

    private static UUID uuid(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return UUID.fromString(value);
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
