package com.urbanmove.reservations.adapter.in.sqs;

import com.urbanmove.reservations.application.port.in.RideEventHandler;
import com.urbanmove.reservations.config.CorrelationId;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ResourceId;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/**
 * Lee la cola de eventos de Viajes. El cuerpo es el sobre común: la suscripción usa entrega en bruto.
 *
 * <p>Si lanza una excepción, el mensaje no se borra: vuelve a la cola y, tras tres intentos, pasa a la
 * DLQ (ADR 0002).
 */
@Component
@ConditionalOnBooleanProperty(name = "urbanmove.events.sqs.enabled")
class RideEventListener {

    private static final Logger LOG = LoggerFactory.getLogger(RideEventListener.class);

    private final RideEventHandler handler;
    private final JsonMapper json;

    RideEventListener(RideEventHandler handler, JsonMapper json) {
        this.handler = handler;
        this.json = json;
    }

    @SqsListener("${urbanmove.events.sqs.rides-queue}")
    void onMessage(String body) {
        JsonNode event = json.readTree(body);
        String type = text(event, "eventType");
        if (!"RideStarted".equals(type)) {
            LOG.info("Ignored {}: this service does not consume it", type);
            return;
        }
        MDC.put(CorrelationId.MDC_KEY, uuid(event, "correlationId").toString());
        try {
            int version = event.path("schemaVersion").asInt(-1);
            if (version != 1) {
                throw new IllegalArgumentException("Unsupported schemaVersion " + version);
            }
            UUID eventId = uuid(event, "eventId");
            JsonNode payload = event.path("payload");
            if (payload.path("reservationId").isNull()) {
                LOG.info("Ignored RideStarted {}: ride without reservation", eventId);
                return;
            }
            boolean applied = handler.rideStarted(eventId, new ReservationId(uuid(payload, "reservationId")),
                    new ResourceId(uuid(payload, "resourceId")));
            LOG.info("{} RideStarted {}", applied ? "Applied" : "Discarded duplicate", eventId);
        } catch (RuntimeException e) {
            // El error que registra después Spring Cloud AWS ya no lleva la correlación.
            LOG.warn("Failed RideStarted: {}", e.getMessage());
            throw e;
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }

    private static UUID uuid(JsonNode node, String field) {
        return UUID.fromString(text(node, field));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString()) {
            throw new IllegalArgumentException("Missing or non-text field " + field);
        }
        return value.asString();
    }
}
