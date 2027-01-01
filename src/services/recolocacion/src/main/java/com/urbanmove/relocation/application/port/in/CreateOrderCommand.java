package com.urbanmove.relocation.application.port.in;

import com.urbanmove.relocation.domain.ResourceType;

import java.util.UUID;

public record CreateOrderCommand(Requester requester, UUID fromZoneId, UUID toZoneId, ResourceType resourceType,
                                 int quantity, String idempotencyKey) {
}
