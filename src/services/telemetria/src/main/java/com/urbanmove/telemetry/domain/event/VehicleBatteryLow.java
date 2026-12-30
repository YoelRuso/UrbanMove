package com.urbanmove.telemetry.domain.event;

import java.time.Instant;
import java.util.UUID;

public record VehicleBatteryLow(
        UUID resourceId,
        int batteryPercent,
        UUID currentZoneId,
        Instant timestamp
) implements DomainEvent {}
