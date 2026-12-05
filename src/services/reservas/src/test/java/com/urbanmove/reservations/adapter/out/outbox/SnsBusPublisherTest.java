package com.urbanmove.reservations.adapter.out.outbox;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** El mensaje a SNS lleva el sobre tal cual, el tópico configurado y el atributo eventType para los filtros. */
class SnsBusPublisherTest {

    private static final String TOPIC = "arn:aws:sns:us-east-1:000000000000:urbanmove-reservas-events";

    @Test
    @SuppressWarnings("unchecked")
    void publishesTheEnvelopeWithTheEventTypeAttribute() {
        SnsClient sns = mock(SnsClient.class);
        String envelope = "{\"eventType\":\"VehicleReserved\"}";

        new SnsBusPublisher(sns, TOPIC).publish("VehicleReserved", envelope);

        ArgumentCaptor<Consumer<PublishRequest.Builder>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(sns).publish(captor.capture());
        PublishRequest.Builder builder = PublishRequest.builder();
        captor.getValue().accept(builder);
        PublishRequest request = builder.build();
        assertThat(request.topicArn()).isEqualTo(TOPIC);
        assertThat(request.message()).isEqualTo(envelope);
        assertThat(request.messageAttributes().get("eventType").stringValue()).isEqualTo("VehicleReserved");
        assertThat(request.messageAttributes().get("eventType").dataType()).isEqualTo("String");
    }
}
