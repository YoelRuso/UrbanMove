package com.urbanmove.relocation.adapter.in.events;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.urbanmove.relocation.application.port.in.DemandHotspotHandler;
import com.urbanmove.relocation.application.port.in.DemandHotspotHandler.Result;
import com.urbanmove.relocation.config.CorrelationId;
import com.urbanmove.relocation.contract.HotspotExample;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventConsumerTest {

    private static final String CORRELATION = "c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f";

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
        logs.stop();
    }

    private static EventConsumer consumer(DemandHotspotHandler handler) {
        return new EventConsumer(JsonMapper.builder().build(), handler);
    }

    @ParameterizedTest
    @EnumSource(Result.class)
    void logsEachOutcomeAndPropagatesCorrelationOnlyDuringHandling(Result result) {
        consumer(event -> {
            assertThat(MDC.get(CorrelationId.MDC_KEY)).isEqualTo(CORRELATION);
            return result;
        }).consume(HotspotExample.message());

        ILoggingEvent log = logs.list.getLast();
        assertThat(log.getLevel()).isEqualTo(Level.INFO);
        assertThat(log.getFormattedMessage()).contains("DemandHotspotDetected", result.name());
        assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
    }

    @Test
    void ignoresOtherEventTypesWithoutCallingTheHandler() {
        consumer(event -> {
            throw new AssertionError("Unexpected call");
        }).consume(HotspotExample.message().replace("DemandHotspotDetected", "VehicleRelocated"));

        assertThat(logs.list.getLast().getFormattedMessage()).startsWith("Ignored VehicleRelocated");
    }

    @Test
    void propagatesFailuresForRetryAndClearsCorrelation() {
        IllegalStateException failure = new IllegalStateException("Database unavailable");
        EventConsumer consumer = consumer(event -> {
            throw failure;
        });
        assertThatThrownBy(() -> consumer.consume(HotspotExample.message())).isSameAs(failure);
        assertThat(logs.list.getLast().getFormattedMessage()).startsWith("Failed DemandHotspotDetected");
        assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
        assertThatThrownBy(() -> consumer.consume("not json")).isInstanceOf(UnsupportedEventException.class);
        assertThat(logs.list.getLast().getLevel()).isEqualTo(Level.WARN);
    }
}
