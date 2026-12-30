package com.urbanmove.telemetry.adapter.in.events;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.urbanmove.telemetry.application.exception.TelemetryNotFoundException;
import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;
import com.urbanmove.telemetry.config.CorrelationId;
import com.urbanmove.telemetry.contract.Contracts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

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

    private static EventConsumer consumer(TelemetryEventHandler handler) {
        return new EventConsumer(JsonMapper.builder().build(), handler);
    }

    private String lastMessage() {
        return logs.list.getLast().getFormattedMessage();
    }

    @Test
    void aFailureIsLoggedWithTheCorrelationIdAndRethrown() {
        TelemetryNotFoundException failure = new TelemetryNotFoundException("unknown");
        TelemetryEventHandler handler = mock(TelemetryEventHandler.class);
        when(handler.recharge(any())).thenThrow(failure);

        assertThatThrownBy(() -> consumer(handler).consume(Contracts.eventExample("MaintenanceTaskFinished")))
                .isSameAs(failure);

        ILoggingEvent line = logs.list.getLast();
        assertThat(line.getLevel()).isEqualTo(Level.WARN);
        assertThat(lastMessage()).startsWith("Failed MaintenanceTaskFinished");
        assertThat(line.getMDCPropertyMap()).containsEntry(CorrelationId.MDC_KEY, EXAMPLE_CORRELATION);
        assertThat(MDC.get(CorrelationId.MDC_KEY)).as("MDC limpio tras el mensaje").isNull();
    }

    @Test
    void appliedDuplicatedAndIgnoredEventsAreToldApartInTheLogs() {
        consumer(new RecordingHandler()).consume(Contracts.eventExample("RideFinished"));
        assertThat(lastMessage()).startsWith("Applied RideFinished");

        consumer(new RecordingHandler(false)).consume(Contracts.eventExample("RideFinished"));
        assertThat(lastMessage()).startsWith("Discarded duplicate RideFinished");

        RecordingHandler handler = new RecordingHandler();
        consumer(handler).consume(Contracts.eventExample("RideStarted"));
        assertThat(lastMessage()).startsWith("Ignored RideStarted");
        assertThat(handler.commands).isEmpty();
    }

    @Test
    void aMessageThatIsNotAnEnvelopeIsLoggedAndRethrown() {
        assertThatThrownBy(() -> consumer(new RecordingHandler()).consume("not json"))
                .isInstanceOf(UnsupportedEventException.class);

        assertThat(logs.list.getLast().getLevel()).isEqualTo(Level.WARN);
        assertThat(lastMessage()).startsWith("Rejected message");
    }
}
