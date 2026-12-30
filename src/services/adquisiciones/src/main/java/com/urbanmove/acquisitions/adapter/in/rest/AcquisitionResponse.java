package com.urbanmove.acquisitions.adapter.in.rest;

import com.urbanmove.acquisitions.domain.Acquisition;
import com.urbanmove.acquisitions.domain.ResourceType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record AcquisitionResponse(UUID id, ResourceType resourceType, String model, int quantity, UUID initialZoneId,
                           Instant purchasedAt, UUID registeredBy, Instant registeredAt, List<UUID> resourceIds) {

    static AcquisitionResponse from(Acquisition a) {
        return new AcquisitionResponse(a.id(), a.resourceType(), a.model(), a.resourceIds().size(), a.initialZoneId(),
                a.purchasedAt(), a.registeredBy().value(), a.registeredAt(), a.resourceIds());
    }
}
