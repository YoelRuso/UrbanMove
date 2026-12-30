package com.urbanmove.relocation.adapter.in.rest;

import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationOrigin;
import com.urbanmove.relocation.domain.RelocationStatus;
import com.urbanmove.relocation.domain.ResourceType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record RelocationOrderResponse(UUID id, UUID fromZoneId, UUID toZoneId, ResourceType resourceType, int quantity,
                               RelocationStatus status, RelocationOrigin origin, UUID assigneeId,
                               List<UUID> movedResourceIds, Instant createdAt, Instant startedAt, Instant closedAt) {

    static RelocationOrderResponse from(RelocationOrder order) {
        return new RelocationOrderResponse(order.id(), order.fromZoneId(), order.toZoneId(), order.resourceType(),
                order.quantity(), order.status(), order.origin(), order.assigneeId(), order.movedResourceIds(),
                order.createdAt(), order.startedAt(), order.closedAt());
    }
}
