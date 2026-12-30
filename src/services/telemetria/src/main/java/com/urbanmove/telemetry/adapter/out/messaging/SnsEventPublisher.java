package com.urbanmove.telemetry.adapter.out.messaging;

import com.urbanmove.telemetry.application.port.out.EventPublisher;
import com.urbanmove.telemetry.domain.event.DomainEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Publicador provisional: solo avisa en el log.
 *
 * <p>PENDIENTE: publicar en SNS a través de un outbox transaccional (ADR 0002).
 */
@Component
class SnsEventPublisher implements EventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(SnsEventPublisher.class);

    @Override
    public void publish(DomainEvent event) {
        LOG.warn("Event not published, publishing is not implemented yet: {}", event.getClass().getSimpleName());
    }
}
