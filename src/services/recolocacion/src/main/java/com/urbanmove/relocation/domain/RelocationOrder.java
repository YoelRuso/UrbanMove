package com.urbanmove.relocation.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record RelocationOrder(UUID id, UUID fromZoneId, UUID toZoneId, ResourceType resourceType, int quantity,
                              RelocationStatus status, RelocationOrigin origin, UUID assigneeId,
                              List<UUID> movedResourceIds, Instant createdAt, Instant startedAt, Instant closedAt) {

    public static final int MAX_QUANTITY = 50;
    public static final String ORDER_CREATED = "RelocationOrderCreated";
    public static final String ORDER_COMPLETED = "RelocationOrderCompleted";
    public static final String VEHICLE_RELOCATED = "VehicleRelocated";

    public RelocationOrder {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(fromZoneId, "fromZoneId");
        Objects.requireNonNull(toZoneId, "toZoneId");
        Objects.requireNonNull(resourceType, "resourceType");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(createdAt, "createdAt");
        if (fromZoneId.equals(toZoneId)) {
            throw new IllegalArgumentException("Source and destination zones must differ");
        }
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity must be between 1 and " + MAX_QUANTITY);
        }
        if (status == RelocationStatus.COMPLETED) {
            if (movedResourceIds == null || movedResourceIds.isEmpty() || movedResourceIds.size() > quantity
                    || movedResourceIds.stream().anyMatch(Objects::isNull)
                    || new HashSet<>(movedResourceIds).size() != movedResourceIds.size()) {
                throw new IllegalArgumentException("Expected between 1 and " + quantity + " distinct resource IDs");
            }
        } else if (!movedResourceIds.isEmpty()) {
            throw new IllegalArgumentException("Only completed orders can have moved resources");
        }
        movedResourceIds = List.copyOf(movedResourceIds);
    }

    public static RelocationOrder open(UUID from, UUID to, ResourceType type, int quantity, RelocationOrigin origin,
                                       Instant now) {
        return new RelocationOrder(UUID.randomUUID(), from, to, type, quantity, RelocationStatus.OPEN, origin,
                null, List.of(), now, null, null);
    }

    /** La clave de idempotencia devuelve la respuesta de creación aunque la orden haya avanzado. */
    public RelocationOrder asCreated() {
        return new RelocationOrder(id, fromZoneId, toZoneId, resourceType, quantity, RelocationStatus.OPEN, origin,
                null, List.of(), createdAt, null, null);
    }

    public RelocationOrder assign(UUID assignee) {
        requirePending(RelocationStatus.ASSIGNED);
        return new RelocationOrder(id, fromZoneId, toZoneId, resourceType, quantity, RelocationStatus.ASSIGNED,
                origin, Objects.requireNonNull(assignee, "assignee"), List.of(), createdAt, null, null);
    }

    public RelocationOrder start(Instant now) {
        if (status != RelocationStatus.ASSIGNED) {
            throw new InvalidTransitionException(status, RelocationStatus.IN_PROGRESS);
        }
        return new RelocationOrder(id, fromZoneId, toZoneId, resourceType, quantity, RelocationStatus.IN_PROGRESS,
                origin, assigneeId, List.of(), createdAt, now, null);
    }

    public RelocationOrder complete(List<UUID> resourceIds, Instant now) {
        if (status != RelocationStatus.IN_PROGRESS) {
            throw new InvalidTransitionException(status, RelocationStatus.COMPLETED);
        }
        return new RelocationOrder(id, fromZoneId, toZoneId, resourceType, quantity, RelocationStatus.COMPLETED,
                origin, assigneeId, resourceIds, createdAt, startedAt, now);
    }

    public RelocationOrder cancel(Instant now) {
        requirePending(RelocationStatus.CANCELLED);
        return new RelocationOrder(id, fromZoneId, toZoneId, resourceType, quantity, RelocationStatus.CANCELLED,
                origin, assigneeId, List.of(), createdAt, null, now);
    }

    private void requirePending(RelocationStatus target) {
        if (status != RelocationStatus.OPEN && status != RelocationStatus.ASSIGNED) {
            throw new InvalidTransitionException(status, target);
        }
    }

    public DomainEvent creationEvent() {
        return new DomainEvent(ORDER_CREATED, id, createdAt, orderPayload(quantity));
    }

    /** El cierre anuncia la cantidad real, que puede ser menor que la prevista. */
    public List<DomainEvent> completionEvents() {
        if (status != RelocationStatus.COMPLETED) {
            throw new InvalidTransitionException(status, RelocationStatus.COMPLETED);
        }
        List<DomainEvent> events = new ArrayList<>();
        events.add(new DomainEvent(ORDER_COMPLETED, id, closedAt, orderPayload(movedResourceIds.size())));
        for (UUID resourceId : movedResourceIds) {
            events.add(new DomainEvent(VEHICLE_RELOCATED, resourceId, closedAt, Map.of(
                    "resourceId", resourceId, "orderId", id, "fromZoneId", fromZoneId, "toZoneId", toZoneId)));
        }
        return List.copyOf(events);
    }

    private Map<String, Object> orderPayload(int count) {
        return Map.of("orderId", id, "fromZoneId", fromZoneId, "toZoneId", toZoneId,
                "resourceType", resourceType, "quantity", count);
    }
}
