package com.urbanmove.availability.adapter.in.sqs;

import com.urbanmove.availability.adapter.in.events.EventConsumer;
import io.awspring.cloud.sqs.annotation.SqsListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de entrada SQS: lee las colas de Disponibilidad y pasa cada mensaje a {@link EventConsumer}.
 *
 * <p>Si el consumidor lanza una excepción, el mensaje no se borra: vuelve a la cola al acabar su tiempo de
 * visibilidad y, tras tres intentos ({@code maxReceiveCount = 3}), pasa a la DLQ (ADR 0002). Las colas se
 * configuran en {@code urbanmove.events.sqs.queues}.
 */
@Component
@ConditionalOnBooleanProperty(name = "urbanmove.events.sqs.enabled", matchIfMissing = true)
class SqsEventListener {

    private final EventConsumer consumer;
    private final JsonMapper json;

    SqsEventListener(EventConsumer consumer, JsonMapper json) {
        this.consumer = consumer;
        this.json = json;
    }

    @SqsListener("#{'${urbanmove.events.sqs.queues}'.split(',')}")
    void onMessage(String body) {
        consumer.consume(unwrapSnsNotification(body));
    }

    /**
     * Con la entrega en bruto de SNS ({@code raw_message_delivery}), el cuerpo es ya el sobre del evento. Sin
     * ella, SNS lo envuelve en una notificación con el sobre en el campo {@code Message}; se aceptan las dos
     * formas para no depender de cómo se configure la suscripción.
     */
    String unwrapSnsNotification(String body) {
        JsonNode root;
        try {
            root = json.readTree(body);
        } catch (JacksonException e) {
            // No es JSON: se pasa tal cual y lo rechaza el consumidor con un error claro.
            return body;
        }
        JsonNode message = root.get("Message");
        boolean isNotification = "Notification".equals(root.path("Type").asString(null));
        return isNotification && message != null && message.isString() ? message.asString() : body;
    }
}
