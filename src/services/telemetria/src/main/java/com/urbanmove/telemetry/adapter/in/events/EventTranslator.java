package com.urbanmove.telemetry.adapter.in.events;

import com.urbanmove.telemetry.application.port.in.InitializeTelemetryCommand;
import com.urbanmove.telemetry.application.port.in.RechargeVehicleCommand;
import com.urbanmove.telemetry.application.port.in.RegisterInspectionCommand;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.in.RelocateVehicleCommand;
import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Traduce un mensaje con el sobre común (src/contracts/events/envelope.v1.json) al caso de uso que hay que
 * llamar. Lee solo los campos que necesita e ignora el resto, como pide el versionado acordado.
 */
class EventTranslator {

    static final int SUPPORTED_SCHEMA_VERSION = 1;

    /** Una recarga terminada deja la batería completa: el contrato no trae el porcentaje. */
    private static final int BATTERY_AFTER_RECHARGE = 100;

    private final JsonMapper json;

    EventTranslator(JsonMapper json) {
        this.json = json;
    }

    /**
     * Sobre leído del mensaje: lo necesario para la correlación y los logs, más la llamada al caso de uso si
     * el evento se consume. La llamada devuelve {@code false} si el evento ya estaba aplicado.
     */
    record Translated(String eventType, UUID eventId, Optional<UUID> correlationId,
                      Optional<Predicate<TelemetryEventHandler>> action) {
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
        return new Translated(eventType, eventId, correlationId, toAction(eventType, eventId, root, payload));
    }

    private static Optional<Predicate<TelemetryEventHandler>> toAction(String eventType, UUID eventId,
                                                                       JsonNode root, JsonNode p) {
        Predicate<TelemetryEventHandler> action = switch (eventType) {
            case "VehiclePurchased" -> {
                var command = new InitializeTelemetryCommand(eventId, uuid(p, "resourceId"),
                        uuid(p, "initialZoneId"), occurredAt(root));
                yield handler -> handler.initialize(command);
            }
            case "RideFinished" -> {
                var command = new RegisterRideCommand(eventId, uuid(p, "resourceId"), uuid(p, "originZoneId"),
                        uuid(p, "destinationZoneId"), duration(p), occurredAt(root));
                yield handler -> handler.registerRide(command);
            }
            case "MaintenanceTaskFinished" -> maintenance(eventId, root, p);
            case "VehicleRelocated" -> {
                var command = new RelocateVehicleCommand(eventId, uuid(p, "resourceId"), uuid(p, "toZoneId"),
                        occurredAt(root));
                yield handler -> handler.relocate(command);
            }
            default -> null;
        };
        return Optional.ofNullable(action);
    }

    private static Predicate<TelemetryEventHandler> maintenance(UUID eventId, JsonNode root, JsonNode p) {
        UUID resourceId = uuid(p, "resourceId");
        Instant at = occurredAt(root);
        String taskType = text(p, "taskType");
        return switch (taskType) {
            case "RECHARGE" -> {
                var command = new RechargeVehicleCommand(eventId, resourceId, BATTERY_AFTER_RECHARGE, at);
                yield handler -> handler.recharge(command);
            }
            case "REPAIR", "INSPECTION" -> {
                var command = new RegisterInspectionCommand(eventId, resourceId, at);
                yield handler -> handler.registerInspection(command);
            }
            default -> throw new UnsupportedEventException("Unknown taskType " + taskType);
        };
    }

    private static Instant occurredAt(JsonNode root) {
        String value = text(root, "occurredAt");
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new UnsupportedEventException("occurredAt is not an ISO-8601 instant", e);
        }
    }

    private static long duration(JsonNode payload) {
        JsonNode value = payload.get("durationSeconds");
        if (value == null || !value.isIntegralNumber() || value.asLong() < 0) {
            throw new UnsupportedEventException("durationSeconds must be a non-negative integer");
        }
        return value.asLong();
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
