package com.urbanmove.relocation.application.port.in;

public interface DemandHotspotHandler {

    enum Result {
        CREATED,
        DUPLICATE,
        NO_PROPOSAL,
        SAME_ZONE,
        ALREADY_ACTIVE
    }

    Result handle(DemandHotspotDetected event);
}
