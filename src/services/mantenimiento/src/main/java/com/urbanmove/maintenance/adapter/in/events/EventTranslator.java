package com.urbanmove.maintenance.adapter.in.events;

import com.urbanmove.maintenance.application.port.in.MaintenanceNeed;
import com.urbanmove.maintenance.domain.MaintenanceReason;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.UUID;

/**
 * Traduce un mensaje con el sobre común (src/contracts/events/envelope.v1.json) a una necesidad de mantenimiento.
 * Lee solo los campos que necesita e ignora el resto, como pide el versionado acordado.
 */
class EventTranslator {

    static final int SUPPORTED_SCHEMA_VERSION = 1;
    static final String BATTERY_LOW = "VehicleBatteryLow";
    static final String MAINTENANCE_REQUIRED = "MaintenanceRequired";

    private final JsonMapper json;

    EventTranslator(JsonMapper json) {
        this.json = json;
    }

    /** Sobre leído del mensaje, más la necesidad si es un evento que este servicio trata. */
    record Translated(String eventType, UUID eventId, Optional<UUID> correlationId, Optional<MaintenanceNeed> need) {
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
        Optional<UUID> correlationId = optionalUuid(root, "correlationId");
        int version = root.path("schemaVersion").asInt(-1);
        if (version != SUPPORTED_SCHEMA_VERSION) {
            throw new UnsupportedEventException(eventType + " has unsupported schemaVersion " + version);
        }
        JsonNode payload = root.path("payload");
        if (!payload.isObject()) {
            throw new UnsupportedEventException(eventType + " has no payload object");
        }
        Optional<MaintenanceReason> reason = switch (eventType) {
            case BATTERY_LOW -> Optional.of(MaintenanceReason.LOW_BATTERY);
            case MAINTENANCE_REQUIRED -> Optional.of(detectedReason(payload));
            default -> Optional.empty();
        };
        return new Translated(eventType, eventId, correlationId,
                reason.map(r -> new MaintenanceNeed(eventId, eventType, uuid(payload, "resourceId"), r,
                        optionalUuid(payload, "incidentId"))));
    }

    /** El contrato solo admite estos dos motivos: la batería baja tiene su propio evento. */
    private static MaintenanceReason detectedReason(JsonNode payload) {
        String value = text(payload, "reason");
        return switch (value) {
            case "BREAKDOWN" -> MaintenanceReason.BREAKDOWN;
            case "EXCESSIVE_USE" -> MaintenanceReason.EXCESSIVE_USE;
            default -> throw new UnsupportedEventException("Unknown reason " + value);
        };
    }

    private static Optional<UUID> optionalUuid(JsonNode node, String field) {
        return node.hasNonNull(field) ? Optional.of(uuid(node, field)) : Optional.empty();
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
