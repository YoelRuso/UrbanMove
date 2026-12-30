package com.urbanmove.telemetry.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Revisión o reparación terminada. */
public record RegisterInspectionCommand(UUID eventId, UUID resourceId, Instant occurredAt) {
}
