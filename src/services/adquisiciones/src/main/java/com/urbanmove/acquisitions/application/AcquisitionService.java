package com.urbanmove.acquisitions.application;

import com.urbanmove.acquisitions.application.port.in.AcquisitionUseCases;
import com.urbanmove.acquisitions.application.port.in.PageQuery;
import com.urbanmove.acquisitions.application.port.in.PageResult;
import com.urbanmove.acquisitions.application.port.in.RegisterAcquisitionCommand;
import com.urbanmove.acquisitions.application.port.in.Requester;
import com.urbanmove.acquisitions.application.port.in.Role;
import com.urbanmove.acquisitions.application.port.out.AcquisitionRepository;
import com.urbanmove.acquisitions.application.port.out.EventPublisher;
import com.urbanmove.acquisitions.application.port.out.IdempotencyKeys;
import com.urbanmove.acquisitions.domain.Acquisition;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Casos de uso en Java puro. La transacción que une la compra y sus eventos la pone la configuración. */
public class AcquisitionService implements AcquisitionUseCases {

    private final AcquisitionRepository acquisitions;
    private final IdempotencyKeys idempotencyKeys;
    private final EventPublisher events;
    private final Clock clock;

    public AcquisitionService(AcquisitionRepository acquisitions, IdempotencyKeys idempotencyKeys,
                              EventPublisher events, Clock clock) {
        this.acquisitions = acquisitions;
        this.idempotencyKeys = idempotencyKeys;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public Acquisition register(RegisterAcquisitionCommand command) {
        requireOperator(command.requester());
        Optional<UUID> previous = idempotencyKeys.find(command.requester().userId(), command.idempotencyKey());
        if (previous.isPresent()) {
            Acquisition original = find(previous.get());
            if (!original.wasRequestedWith(command.resourceType(), command.model(), command.quantity(),
                    command.initialZoneId(), command.purchasedAt())) {
                throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT", "Idempotency-Key was used with other data");
            }
            return original;
        }
        Acquisition acquisition = newAcquisition(command);
        if (!idempotencyKeys.save(command.requester().userId(), command.idempotencyKey(), acquisition.id())) {
            throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT",
                    "Another request with the same Idempotency-Key is in progress");
        }
        acquisitions.insert(acquisition);
        acquisition.purchaseEvents().forEach(events::publish);
        return acquisition;
    }

    @Override
    public Acquisition get(UUID id, Requester requester) {
        requireOperator(requester);
        return find(id);
    }

    @Override
    public PageResult<Acquisition> list(PageQuery page, Requester requester) {
        requireOperator(requester);
        return acquisitions.find(page);
    }

    private Acquisition newAcquisition(RegisterAcquisitionCommand command) {
        Instant now = clock.instant();
        try {
            return Acquisition.register(command.resourceType(), command.model(), command.quantity(),
                    command.initialZoneId(), command.purchasedAt().orElse(now), command.requester().userId(), now);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("INVALID_ACQUISITION", e.getMessage());
        }
    }

    private Acquisition find(UUID id) {
        return acquisitions.findById(id)
                .orElseThrow(() -> new NotFoundException("ACQUISITION_NOT_FOUND", "Acquisition " + id + " not found"));
    }

    private static void requireOperator(Requester requester) {
        if (!requester.has(Role.MAINTENANCE) && !requester.has(Role.ADMIN)) {
            throw new ForbiddenException("FORBIDDEN", "Role MAINTENANCE or ADMIN is required");
        }
    }
}
