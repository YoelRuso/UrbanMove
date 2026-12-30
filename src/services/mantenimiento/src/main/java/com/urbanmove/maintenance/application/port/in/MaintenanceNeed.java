package com.urbanmove.maintenance.application.port.in;

import com.urbanmove.maintenance.domain.MaintenanceReason;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Necesidad de mantenimiento que llega por un evento de la Lambda de detección, con su incidencia si la hay. */
public record MaintenanceNeed(UUID eventId, String eventType, UUID resourceId, MaintenanceReason reason,
                              Optional<UUID> incidentId) {

    public MaintenanceNeed {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(incidentId, "incidentId");
    }
}
