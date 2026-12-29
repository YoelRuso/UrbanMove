package com.urbanmove.incidents.application.port.out;

import com.urbanmove.incidents.application.port.in.PageQuery;
import com.urbanmove.incidents.application.port.in.PageResult;
import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import com.urbanmove.incidents.domain.UserId;

import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository {

    void insert(Incident incident);

    Optional<Incident> findById(UUID id);

    PageResult<Incident> find(Optional<UserId> reporter, Optional<IncidentStatus> status, Optional<UUID> resourceId,
                              PageQuery page);

    /** Devuelve falso si otra petición ya cambió el estado. */
    boolean updateIfStatus(Incident incident, IncidentStatus expected);
}
