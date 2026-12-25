package com.urbanmove.rides.config;

import com.urbanmove.rides.application.port.out.EventPublisher;
import com.urbanmove.rides.domain.RideEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;

/**
 * Envuelve el publicador de eventos para contar {@code rides_started_total} y {@code rides_finished_total}
 * tras confirmar la transacción (docs/06-estandares/logs-y-observabilidad.md). Así no se cuentan ni
 * repeticiones idempotentes ni transacciones revertidas.
 */
final class MeteredEventPublisher implements EventPublisher {

    private final EventPublisher delegate;
    private final Counter started;
    private final Counter finished;

    MeteredEventPublisher(EventPublisher delegate, MeterRegistry registry) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        Objects.requireNonNull(registry, "registry");
        this.started = Counter.builder("rides_started_total")
                .description("Total rides started")
                .tag("service", "viajes")
                .register(registry);
        this.finished = Counter.builder("rides_finished_total")
                .description("Total rides finished")
                .tag("service", "viajes")
                .register(registry);
    }

    @Override
    public void publish(RideEvent event) {
        delegate.publish(event);
        if (RideEvent.RIDE_STARTED.equals(event.type())) {
            afterCommit(started::increment);
        } else if (RideEvent.RIDE_FINISHED.equals(event.type())) {
            afterCommit(finished::increment);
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
