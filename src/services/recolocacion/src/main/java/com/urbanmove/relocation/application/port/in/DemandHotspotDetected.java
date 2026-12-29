package com.urbanmove.relocation.application.port.in;

import com.urbanmove.relocation.domain.ResourceType;

import java.util.Optional;
import java.util.UUID;

public record DemandHotspotDetected(UUID eventId, UUID zoneId, Optional<ResourceType> resourceType,
                                    Optional<UUID> suggestedFromZoneId, Optional<Integer> suggestedQuantity) {

    public static final String EVENT_TYPE = "DemandHotspotDetected";
}
