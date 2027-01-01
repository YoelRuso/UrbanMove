package com.urbanmove.incidents.adapter.in.rest;

import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import com.urbanmove.incidents.domain.IncidentType;

import java.time.Instant;
import java.util.UUID;

record IncidentResponse(UUID id, UUID resourceId, IncidentType type, String description, IncidentStatus status,
                        UUID reportedBy, Instant reportedAt, UUID resolvedBy, Instant resolvedAt, String resolution) {

    static IncidentResponse from(Incident incident) {
        return new IncidentResponse(incident.id(), incident.resourceId(), incident.type(), incident.description(),
                incident.status(), incident.reportedBy().value(), incident.reportedAt(),
                incident.resolvedBy() == null ? null : incident.resolvedBy().value(),
                incident.resolvedAt(), incident.resolution());
    }
}
