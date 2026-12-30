package com.urbanmove.relocation.application;

import com.urbanmove.relocation.application.port.in.CreateOrderCommand;
import com.urbanmove.relocation.application.port.in.DemandHotspotDetected;
import com.urbanmove.relocation.application.port.in.DemandHotspotHandler;
import com.urbanmove.relocation.application.port.in.PageQuery;
import com.urbanmove.relocation.application.port.in.PageResult;
import com.urbanmove.relocation.application.port.in.RelocationUseCases;
import com.urbanmove.relocation.application.port.in.Requester;
import com.urbanmove.relocation.application.port.in.Role;
import com.urbanmove.relocation.application.port.out.EventPublisher;
import com.urbanmove.relocation.application.port.out.IdempotencyKeys;
import com.urbanmove.relocation.application.port.out.ProcessedEvents;
import com.urbanmove.relocation.application.port.out.RelocationOrderRepository;
import com.urbanmove.relocation.domain.InvalidTransitionException;
import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationOrigin;
import com.urbanmove.relocation.domain.RelocationStatus;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

public class RelocationService implements RelocationUseCases, DemandHotspotHandler {

    private final RelocationOrderRepository orders;
    private final IdempotencyKeys idempotencyKeys;
    private final ProcessedEvents processedEvents;
    private final EventPublisher events;
    private final Clock clock;

    public RelocationService(RelocationOrderRepository orders, IdempotencyKeys idempotencyKeys,
                             ProcessedEvents processedEvents, EventPublisher events, Clock clock) {
        this.orders = orders;
        this.idempotencyKeys = idempotencyKeys;
        this.processedEvents = processedEvents;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public RelocationOrder create(CreateOrderCommand command) {
        requireOperator(command.requester());
        Optional<UUID> previous = idempotencyKeys.find(command.requester().userId(), command.idempotencyKey());
        if (previous.isPresent()) {
            RelocationOrder original = find(previous.get()).asCreated();
            if (!original.fromZoneId().equals(command.fromZoneId()) || !original.toZoneId().equals(command.toZoneId())
                    || original.resourceType() != command.resourceType() || original.quantity() != command.quantity()) {
                throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT", "Idempotency-Key was used with other data");
            }
            return original;
        }
        RelocationOrder order = newManualOrder(command);
        if (!idempotencyKeys.save(command.requester().userId(), command.idempotencyKey(), order.id())) {
            throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT",
                    "Another request with the same Idempotency-Key is in progress");
        }
        if (!insert(order)) {
            throw new ConflictException("ACTIVE_ORDER_EXISTS",
                    "An active order already exists for this destination and resource type");
        }
        return order;
    }

    private RelocationOrder newManualOrder(CreateOrderCommand command) {
        if (command.fromZoneId().equals(command.toZoneId())) {
            throw new InvalidRequestException("SAME_ZONE", "Source and destination zones must differ");
        }
        try {
            return RelocationOrder.open(command.fromZoneId(), command.toZoneId(), command.resourceType(),
                    command.quantity(), RelocationOrigin.MANUAL, clock.instant());
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("BAD_REQUEST", e.getMessage());
        }
    }

    @Override
    public Result handle(DemandHotspotDetected event) {
        Instant now = clock.instant();
        if (!processedEvents.markProcessed(event.eventId(), DemandHotspotDetected.EVENT_TYPE, now)) {
            return Result.DUPLICATE;
        }
        if (event.resourceType().isEmpty() || event.suggestedFromZoneId().isEmpty()
                || event.suggestedQuantity().isEmpty()) {
            return Result.NO_PROPOSAL;
        }
        UUID from = event.suggestedFromZoneId().get();
        if (from.equals(event.zoneId())) {
            return Result.SAME_ZONE;
        }
        int quantity = Math.min(event.suggestedQuantity().get(), RelocationOrder.MAX_QUANTITY);
        RelocationOrder order = RelocationOrder.open(from, event.zoneId(), event.resourceType().get(), quantity,
                RelocationOrigin.DEMAND, now);
        return insert(order) ? Result.CREATED : Result.ALREADY_ACTIVE;
    }

    private boolean insert(RelocationOrder order) {
        if (!orders.insertIfFree(order)) {
            return false;
        }
        events.publish(order.creationEvent());
        return true;
    }

    @Override
    public RelocationOrder get(UUID id, Requester requester) {
        requireOperator(requester);
        return find(id);
    }

    @Override
    public PageResult<RelocationOrder> list(Optional<RelocationStatus> status, Optional<UUID> toZoneId,
                                            PageQuery page, Requester requester) {
        requireOperator(requester);
        return orders.find(status, toZoneId, page);
    }

    @Override
    public RelocationOrder assign(UUID id, Optional<UUID> assigneeId, Requester requester) {
        return change(id, requester, order -> order.assign(assigneeId.orElse(requester.userId().value())));
    }

    @Override
    public RelocationOrder start(UUID id, Requester requester) {
        return change(id, requester, order -> order.start(clock.instant()));
    }

    @Override
    public RelocationOrder complete(UUID id, List<UUID> resourceIds, Requester requester) {
        RelocationOrder completed;
        try {
            completed = change(id, requester, order -> order.complete(resourceIds, clock.instant()));
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("INVALID_MOVED_RESOURCES", e.getMessage());
        }
        completed.completionEvents().forEach(events::publish);
        return completed;
    }

    @Override
    public RelocationOrder cancel(UUID id, Requester requester) {
        return change(id, requester, order -> order.cancel(clock.instant()));
    }

    private RelocationOrder change(UUID id, Requester requester, UnaryOperator<RelocationOrder> transition) {
        RelocationOrder current = get(id, requester);
        RelocationOrder updated;
        try {
            updated = transition.apply(current);
        } catch (InvalidTransitionException e) {
            throw new ConflictException("INVALID_STATE", e.getMessage());
        }
        if (!orders.updateIfUnchanged(updated, current)) {
            throw new ConflictException("INVALID_STATE", "Relocation order " + id + " changed concurrently");
        }
        return updated;
    }

    private RelocationOrder find(UUID id) {
        return orders.findById(id).orElseThrow(() -> new NotFoundException("RELOCATION_ORDER_NOT_FOUND",
                "Relocation order " + id + " not found"));
    }

    private static void requireOperator(Requester requester) {
        if (!requester.has(Role.MAINTENANCE) && !requester.has(Role.ADMIN)) {
            throw new ForbiddenException("FORBIDDEN", "Role MAINTENANCE or ADMIN is required");
        }
    }
}
