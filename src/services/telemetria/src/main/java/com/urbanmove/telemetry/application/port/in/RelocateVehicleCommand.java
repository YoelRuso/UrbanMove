package com.urbanmove.telemetry.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Recurso movido a otra zona. */
public record RelocateVehicleCommand(UUID eventId, UUID resourceId, UUID newZoneId, Instant occurredAt) {
}
