package com.urbanmove.telemetry.application.port.in;

import java.time.Instant;
import java.util.UUID;

/** Fin de un viaje ({@code RideFinished}). */
public record RegisterRideCommand(UUID eventId, UUID resourceId, UUID originZoneId, UUID destinationZoneId,
                                  long durationSeconds, Instant occurredAt) {
}
