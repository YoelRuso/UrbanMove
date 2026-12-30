package com.urbanmove.telemetry.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Recarga terminada. */
public record RechargeVehicleCommand(UUID eventId, UUID resourceId, int newBatteryPercent, Instant occurredAt) {
}
