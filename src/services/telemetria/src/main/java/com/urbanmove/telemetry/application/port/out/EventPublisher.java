package com.urbanmove.telemetry.application.port.out;

import com.urbanmove.telemetry.domain.event.DomainEvent;

@FunctionalInterface
public interface EventPublisher {
    void publish(DomainEvent event);
}
