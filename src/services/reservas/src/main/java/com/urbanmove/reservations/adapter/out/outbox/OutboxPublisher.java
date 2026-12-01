package com.urbanmove.reservations.adapter.out.outbox;

import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.domain.ReservationEvent;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Adaptador de salida: escribe el evento en la tabla {@code outbox} dentro de la misma transacción
 * que el cambio de la reserva. Así no se pierde un evento si el bus no está disponible.
 *
 * <p>PENDIENTE: el relay que lee el outbox y lo envía a SNS, y el sobre común del mensaje
 * (docs/03-eventos/sobre-comun.md).
 */
@Component
class OutboxPublisher implements EventPublisher {

    private final OutboxJpaRepository outbox;

    OutboxPublisher(OutboxJpaRepository outbox) {
        this.outbox = outbox;
    }

    @Override
    public void publish(ReservationEvent event) {
        outbox.save(new OutboxEntity(UUID.randomUUID(), event.type(), event.reservationId().value(),
                event.occurredAt()));
    }
}
