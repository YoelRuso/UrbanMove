package com.urbanmove.incidents.application;

import com.urbanmove.incidents.application.port.in.IncidentUseCases;
import com.urbanmove.incidents.application.port.in.PageQuery;
import com.urbanmove.incidents.application.port.in.PageResult;
import com.urbanmove.incidents.application.port.in.ReportIncidentCommand;
import com.urbanmove.incidents.application.port.in.Requester;
import com.urbanmove.incidents.application.port.in.Role;
import com.urbanmove.incidents.application.port.out.EventPublisher;
import com.urbanmove.incidents.application.port.out.IdempotencyKeys;
import com.urbanmove.incidents.application.port.out.IncidentRepository;
import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import com.urbanmove.incidents.domain.InvalidTransitionException;
import com.urbanmove.incidents.domain.UserId;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

public class IncidentService implements IncidentUseCases {

    private final IncidentRepository incidents;
    private final IdempotencyKeys idempotencyKeys;
    private final EventPublisher events;
    private final Clock clock;

    public IncidentService(IncidentRepository incidents, IdempotencyKeys idempotencyKeys,
                           EventPublisher events, Clock clock) {
        this.incidents = incidents;
        this.idempotencyKeys = idempotencyKeys;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public Incident report(ReportIncidentCommand command) {
        requireAccess(command.requester());
        UserId reporter = command.requester().userId();
        Optional<UUID> previous = idempotencyKeys.find(reporter, command.idempotencyKey());
        if (previous.isPresent()) {
            Incident original = find(previous.get()).originalReport();
            if (!original.resourceId().equals(command.resourceId()) || original.type() != command.type()
                    || !original.description().equals(command.description())) {
                throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT", "Idempotency-Key was used with other data");
            }
            return original;
        }
        Incident incident;
        try {
            incident = Incident.report(command.resourceId(), command.type(), command.description(), reporter,
                    clock.instant());
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("INVALID_INCIDENT", e.getMessage(), e);
        }
        if (!idempotencyKeys.save(reporter, command.idempotencyKey(), incident.id())) {
            throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT",
                    "Another request with the same Idempotency-Key is in progress");
        }
        incidents.insert(incident);
        events.publish(incident.reportedEvent());
        return incident;
    }

    @Override
    public Incident get(UUID id, Requester requester) {
        requireAccess(requester);
        Incident incident = find(id);
        if (!isOperator(requester) && !incident.reportedBy().equals(requester.userId())) {
            throw new ForbiddenException("FORBIDDEN", "Only the reporter or an operator can view this incident");
        }
        return incident;
    }

    @Override
    public PageResult<Incident> list(Optional<IncidentStatus> status, Optional<UUID> resourceId, PageQuery page,
                                     Requester requester) {
        requireAccess(requester);
        Optional<UserId> reporter = isOperator(requester) ? Optional.empty() : Optional.of(requester.userId());
        return incidents.find(reporter, status, resourceId, page);
    }

    @Override
    public Incident resolve(UUID id, String resolution, Requester requester) {
        if (!isOperator(requester)) {
            throw new ForbiddenException("FORBIDDEN", "Role MAINTENANCE or ADMIN is required");
        }
        Incident incident = find(id);
        Incident resolved;
        try {
            resolved = incident.resolve(requester.userId(), resolution, clock.instant());
        } catch (InvalidTransitionException e) {
            throw new ConflictException("INVALID_STATE", e.getMessage(), e);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("INVALID_RESOLUTION", e.getMessage(), e);
        }
        if (!incidents.updateIfStatus(resolved, IncidentStatus.REPORTED)) {
            throw new ConflictException("INVALID_STATE", "Incident " + id + " is no longer reported");
        }
        return resolved;
    }

    private Incident find(UUID id) {
        return incidents.findById(id)
                .orElseThrow(() -> new NotFoundException("INCIDENT_NOT_FOUND", "Incident " + id + " not found"));
    }

    private static void requireAccess(Requester requester) {
        if (!requester.has(Role.USER) && !isOperator(requester)) {
            throw new ForbiddenException("FORBIDDEN", "Role USER, MAINTENANCE or ADMIN is required");
        }
    }

    private static boolean isOperator(Requester requester) {
        return requester.has(Role.MAINTENANCE) || requester.has(Role.ADMIN);
    }
}
