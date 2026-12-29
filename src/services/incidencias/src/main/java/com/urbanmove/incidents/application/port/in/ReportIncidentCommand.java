package com.urbanmove.incidents.application.port.in;

import com.urbanmove.incidents.domain.IncidentType;

import java.util.UUID;

public record ReportIncidentCommand(Requester requester, UUID resourceId, IncidentType type, String description,
                                    String idempotencyKey) {
}
