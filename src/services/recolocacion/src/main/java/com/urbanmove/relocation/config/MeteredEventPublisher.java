package com.urbanmove.relocation.config;

import com.urbanmove.relocation.application.port.out.EventPublisher;
import com.urbanmove.relocation.domain.DomainEvent;
import com.urbanmove.relocation.domain.RelocationOrder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

final class MeteredEventPublisher implements EventPublisher {

    private final EventPublisher delegate;
    private final Counter completed;

    MeteredEventPublisher(EventPublisher delegate, MeterRegistry registry) {
        this.delegate = delegate;
        this.completed = Counter.builder("relocation_orders_completed_total")
                .description("Total relocation orders completed")
                .tag("service", "recolocacion")
                .register(registry);
    }

    @Override
    public void publish(DomainEvent event) {
        delegate.publish(event);
        if (RelocationOrder.ORDER_COMPLETED.equals(event.type())) {
            // Si falla la escritura de algún traslado posterior, tampoco se cuenta la orden.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    completed.increment();
                }
            });
        }
    }
}
