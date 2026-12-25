package com.urbanmove.reservations.config;

import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.domain.ReservationEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Objects;

/**
 * Envuelve el publicador de eventos para contar {@code reservations_created_total} tras confirmar la
 * transacción (docs/06-estandares/logs-y-observabilidad.md). Así no se cuentan ni repeticiones
 * idempotentes ni transacciones revertidas.
 */
final class MeteredEventPublisher implements EventPublisher {

    private final EventPublisher delegate;
    private final Counter created;

    MeteredEventPublisher(EventPublisher delegate, MeterRegistry registry) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        Objects.requireNonNull(registry, "registry");
        this.created = Counter.builder("reservations_created_total")
                .description("Total reservations created")
                .tag("service", "reservas")
                .register(registry);
    }

    @Override
    public void publish(ReservationEvent event) {
        delegate.publish(event);
        if (ReservationEvent.VEHICLE_RESERVED.equals(event.type())) {
            afterCommit(created::increment);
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
