package com.urbanmove.incidents.application.port.in;

import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;

import java.util.Optional;
import java.util.UUID;

public interface IncidentUseCases {

    Incident report(ReportIncidentCommand command);

    Incident get(UUID id, Requester requester);

    PageResult<Incident> list(Optional<IncidentStatus> status, Optional<UUID> resourceId, PageQuery page,
                              Requester requester);

    Incident resolve(UUID id, String resolution, Requester requester);
}
