package com.urbanmove.telemetry.domain.event;

import java.time.Instant;

public interface DomainEvent {
    Instant timestamp();
}
