package com.urbanmove.incidents.config;

import com.urbanmove.incidents.application.port.out.EventPublisher;
import com.urbanmove.incidents.domain.DomainEvent;
import com.urbanmove.incidents.domain.Incident;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Contar tras la confirmación evita incluir altas revertidas o repetidas. */
final class MeteredEventPublisher implements EventPublisher {

    private final EventPublisher delegate;
    private final Counter reported;

    MeteredEventPublisher(EventPublisher delegate, MeterRegistry registry) {
        this.delegate = delegate;
        this.reported = Counter.builder("incidents_reported_total")
                .description("Total incidents reported")
                .tag("service", "incidencias")
                .register(registry);
    }

    @Override
    public void publish(DomainEvent event) {
        delegate.publish(event);
        if (Incident.INCIDENT_REPORTED.equals(event.type())) {
            afterCommit(reported::increment);
        }
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }
}
