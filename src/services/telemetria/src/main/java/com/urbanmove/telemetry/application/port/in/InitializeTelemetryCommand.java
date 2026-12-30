package com.urbanmove.telemetry.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Alta de un recurso ({@code VehiclePurchased}). */
public record InitializeTelemetryCommand(UUID eventId, UUID resourceId, UUID zoneId, Instant occurredAt) {
}
