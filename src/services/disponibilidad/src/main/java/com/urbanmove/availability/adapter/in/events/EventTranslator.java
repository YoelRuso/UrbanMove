package com.urbanmove.availability.adapter.in.events;

import com.urbanmove.availability.application.port.in.ResourceEvent;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Traduce un mensaje con el sobre común (src/contracts/events/envelope.v1.json) al evento de la aplicación.
 * Lee solo los campos que necesita e ignora el resto, como pide el versionado acordado.
 */
class EventTranslator {

    static final int SUPPORTED_SCHEMA_VERSION = 1;

    /**
     * Eventos que Disponibilidad consume (ficha, §6) pero cuyas transiciones siguen abiertas en
     * docs/01-arquitectura/estados-recurso.md. Se descartan sin cambiar el estado hasta que se decidan.
     */
    static final Set<String> PENDING_TRANSITIONS = Set.of(
            "VehicleBatteryLow", "VehicleWithdrawnForMaintenance", "VehicleReturnedToService");

    private final JsonMapper json;

    EventTranslator(JsonMapper json) {
        this.json = json;
    }

    /** Sobre leído del mensaje: lo necesario para la correlación y los logs, más el evento si se trata. */
    record Translated(String eventType, UUID eventId, Optional<UUID> correlationId, Optional<ResourceEvent> event) {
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
        return new Translated(eventType, eventId, correlationId, toEvent(eventType, eventId, payload));
    }

    private static Optional<ResourceEvent> toEvent(String eventType, UUID eventId, JsonNode p) {
        return Optional.ofNullable(switch (eventType) {
            case "VehiclePurchased" -> new ResourceEvent.VehiclePurchased(eventId, resource(p),
                    resourceType(p), new ZoneId(uuid(p, "initialZoneId")));
            case "VehicleReserved" -> new ResourceEvent.VehicleReserved(eventId, resource(p));
            case "ReservationCancelled" -> new ResourceEvent.ReservationCancelled(eventId, resource(p));
            case "ReservationExpired" -> new ResourceEvent.ReservationExpired(eventId, resource(p));
            case "RideStarted" -> new ResourceEvent.RideStarted(eventId, resource(p));
            case "RideFinished" -> new ResourceEvent.RideFinished(eventId, resource(p),
                    new ZoneId(uuid(p, "destinationZoneId")));
            default -> null;
        });
    }

    private static ResourceId resource(JsonNode payload) {
        return new ResourceId(uuid(payload, "resourceId"));
    }

    private static ResourceType resourceType(JsonNode payload) {
        String value = text(payload, "resourceType");
        try {
            return ResourceType.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new UnsupportedEventException("Unknown resourceType " + value, e);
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
