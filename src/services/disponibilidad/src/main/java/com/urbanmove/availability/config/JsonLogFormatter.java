package com.urbanmove.availability.config;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;

import java.time.Instant;

/**
 * Log en JSON por la salida estándar con los campos acordados: {@code timestamp}, {@code level},
 * {@code service}, {@code correlationId} y {@code message} (docs/06-estandares/logs-y-observabilidad.md).
 * Se activa con {@code logging.structured.format.console}.
 */
public class JsonLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

    private final JsonWriter<ILoggingEvent> writer;

    public JsonLogFormatter(Environment environment) {
        String service = environment.getProperty("spring.application.name", "disponibilidad");
        this.writer = JsonWriter.<ILoggingEvent>of(members -> {
            members.add("timestamp", event -> Instant.ofEpochMilli(event.getTimeStamp()).toString());
            members.add("level", event -> event.getLevel().toString());
            members.add("service", service);
            members.add("correlationId", event -> event.getMDCPropertyMap().get(CorrelationId.MDC_KEY))
                    .whenNotNull();
            members.add("logger", ILoggingEvent::getLoggerName);
            members.add("message", ILoggingEvent::getFormattedMessage);
            members.add("error", ILoggingEvent::getThrowableProxy).whenNotNull()
                    .as(JsonLogFormatter::stackTrace);
        }).withNewLineAtEnd();
    }

    @Override
    public String format(ILoggingEvent event) {
        return writer.writeToString(event);
    }

    private static String stackTrace(IThrowableProxy throwable) {
        return ThrowableProxyUtil.asString(throwable);
    }
}
