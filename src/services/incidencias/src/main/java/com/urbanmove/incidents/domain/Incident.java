package com.urbanmove.incidents.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record Incident(UUID id, UUID resourceId, IncidentType type, String description, IncidentStatus status,
                       UserId reportedBy, Instant reportedAt, UserId resolvedBy, Instant resolvedAt, String resolution) {

    public static final int MAX_TEXT_LENGTH = 500;
    public static final String INCIDENT_REPORTED = "IncidentReported";

    public Incident {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(reportedBy, "reportedBy");
        Objects.requireNonNull(reportedAt, "reportedAt");
        if (description == null || description.isBlank() || description.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException("description must be non-blank and at most 500 characters");
        }
        if (status == IncidentStatus.REPORTED) {
            if (resolvedBy != null || resolvedAt != null || resolution != null) {
                throw new IllegalArgumentException("A reported incident cannot have resolution details");
            }
        } else {
            Objects.requireNonNull(resolvedBy, "resolvedBy");
            Objects.requireNonNull(resolvedAt, "resolvedAt");
            if (resolution == null || resolution.isEmpty() || resolution.length() > MAX_TEXT_LENGTH) {
                throw new IllegalArgumentException("resolution must have between 1 and 500 characters");
            }
            if (resolvedAt.isBefore(reportedAt)) {
                throw new IllegalArgumentException("resolvedAt cannot precede reportedAt");
            }
        }
    }

    public static Incident report(UUID resourceId, IncidentType type, String description, UserId reporter, Instant now) {
        return new Incident(UUID.randomUUID(), resourceId, type, description, IncidentStatus.REPORTED,
                reporter, now, null, null, null);
    }

    public Incident resolve(UserId operator, String text, Instant now) {
        if (status != IncidentStatus.REPORTED) {
            throw new InvalidTransitionException("Incident " + id + " is already resolved");
        }
        return new Incident(id, resourceId, type, description, IncidentStatus.RESOLVED, reportedBy, reportedAt,
                operator, now, text);
    }

    /** Un reintento debe recibir la respuesta del alta aunque ya se haya resuelto la incidencia. */
    public Incident originalReport() {
        return new Incident(id, resourceId, type, description, IncidentStatus.REPORTED, reportedBy, reportedAt,
                null, null, null);
    }

    /** El texto libre puede contener datos personales y se queda fuera del evento. */
    public DomainEvent reportedEvent() {
        return new DomainEvent(INCIDENT_REPORTED, id, reportedAt,
                Map.of("incidentId", id, "resourceId", resourceId, "type", type));
    }
}
