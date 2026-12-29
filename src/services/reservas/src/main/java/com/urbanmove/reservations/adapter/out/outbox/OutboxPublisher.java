package com.urbanmove.reservations.adapter.out.outbox;

import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.config.CorrelationId;
import com.urbanmove.reservations.domain.ReservationEvent;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/**
 * Adaptador de salida: escribe el evento, ya con el sobre común, en la tabla {@code outbox} dentro de la
 * misma transacción que el cambio de la reserva. Así no se pierde un evento si el bus no está disponible.
 * El {@code correlationId} es el de la petición en curso.
 *
 * <p>{@link OutboxRelay} lee el outbox y envía {@code envelope} a SNS.
 */
@Component
class OutboxPublisher implements EventPublisher {

    private final OutboxJpaRepository outbox;
    private final JsonMapper json;

    OutboxPublisher(OutboxJpaRepository outbox, JsonMapper json) {
        this.outbox = outbox;
        this.json = json;
    }

    @Override
    public void publish(ReservationEvent event) {
        EventEnvelope envelope = EventEnvelope.of(event, UUID.randomUUID(), CorrelationId.currentOrNew());
        outbox.save(new OutboxEntity(envelope.eventId(), event.type(), event.reservationId().value(),
                event.occurredAt(), envelope.correlationId(), envelope.schemaVersion(),
                json.writeValueAsString(envelope)));
    }
}
