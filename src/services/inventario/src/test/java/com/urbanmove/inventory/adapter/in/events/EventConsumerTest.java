package com.urbanmove.inventory.adapter.in.events;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.urbanmove.inventory.application.DuplicateAssetException;
import com.urbanmove.inventory.application.port.in.PurchaseHandler;
import com.urbanmove.inventory.config.CorrelationId;
import com.urbanmove.inventory.contract.Contracts;
import com.urbanmove.inventory.domain.ResourceId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los logs del consumidor llevan el correlationId del evento, también cuando falla. */
class EventConsumerTest {

    /** correlationId de los ejemplos de src/contracts/events/examples. */
    private static final String EXAMPLE_CORRELATION = "c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f";

    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(EventConsumer.class);

    @BeforeEach
    void captureLogs() {
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void stopCapturing() {
        logger.detachAppender(logs);
    }

    private static EventConsumer consumer(PurchaseHandler handler) {
        return new EventConsumer(JsonMapper.builder().build(), handler);
    }

    @Test
    void aFailureIsLoggedWithTheCorrelationIdAndRethrown() {
        DuplicateAssetException failure = new DuplicateAssetException(new ResourceId(UUID.randomUUID()),
                UUID.randomUUID());
        EventConsumer consumer = consumer(event -> {
            throw failure;
        });

        assertThatThrownBy(() -> consumer.consume(Contracts.eventExample("VehiclePurchased"))).isSameAs(failure);

        ILoggingEvent line = logs.list.getLast();
        assertThat(line.getLevel()).isEqualTo(Level.WARN);
        assertThat(line.getFormattedMessage()).startsWith("Failed VehiclePurchased").contains("already exists");
        assertThat(line.getMDCPropertyMap()).containsEntry(CorrelationId.MDC_KEY, EXAMPLE_CORRELATION);
        assertThat(MDC.get(CorrelationId.MDC_KEY)).as("MDC limpio tras el mensaje").isNull();
    }

    @Test
    void appliedAndDuplicateEventsAreLoggedWithTheCorrelationId() {
        consumer(event -> true).consume(Contracts.eventExample("VehiclePurchased"));
        assertThat(logs.list.getLast().getFormattedMessage()).startsWith("Applied VehiclePurchased");
        assertThat(logs.list.getLast().getMDCPropertyMap()).containsEntry(CorrelationId.MDC_KEY, EXAMPLE_CORRELATION);

        consumer(event -> false).consume(Contracts.eventExample("VehiclePurchased"));
        assertThat(logs.list.getLast().getFormattedMessage()).startsWith("Discarded duplicate VehiclePurchased");
    }

    @Test
    void anEventThatIsNotConsumedIsIgnoredWithoutCallingTheApplication() {
        consumer(event -> {
            throw new AssertionError("no debería llamarse");
        }).consume(Contracts.eventExample("VehicleReserved"));

        assertThat(logs.list.getLast().getFormattedMessage()).startsWith("Ignored VehicleReserved");
    }

    @Test
    void aMessageThatIsNotAnEnvelopeIsLoggedAndRethrown() {
        assertThatThrownBy(() -> consumer(event -> true).consume("not json"))
                .isInstanceOf(UnsupportedEventException.class);

        assertThat(logs.list.getLast().getLevel()).isEqualTo(Level.WARN);
        assertThat(logs.list.getLast().getFormattedMessage()).startsWith("Rejected message");
    }
}
