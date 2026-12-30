package com.urbanmove.acquisitions.adapter.out.outbox;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.MessageAttributeValue;

import java.util.Map;

/**
 * Publica en el tópico del servicio ({@code urbanmove-adquisiciones-events}, docs/03-eventos/contratos-de-eventos.md).
 * El atributo {@code eventType} permite a cada cola suscribirse solo a los eventos que consume (ADR 0002).
 */
@Component
@ConditionalOnBooleanProperty(name = "urbanmove.outbox.relay.enabled", matchIfMissing = true)
class SnsBusPublisher implements BusPublisher {

    static final String EVENT_TYPE_ATTRIBUTE = "eventType";

    private final SnsClient sns;
    private final String topicArn;

    SnsBusPublisher(SnsClient sns, @Value("${urbanmove.events.sns.topic-arn}") String topicArn) {
        this.sns = sns;
        this.topicArn = topicArn;
    }

    @Override
    public void publish(String eventType, String envelope) {
        sns.publish(request -> request
                .topicArn(topicArn)
                .message(envelope)
                .messageAttributes(Map.of(EVENT_TYPE_ATTRIBUTE, MessageAttributeValue.builder()
                        .dataType("String").stringValue(eventType).build())));
    }
}
