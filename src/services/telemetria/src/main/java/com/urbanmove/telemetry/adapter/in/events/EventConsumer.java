package com.urbanmove.telemetry.adapter.in.events;

import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;
import com.urbanmove.telemetry.config.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de entrada de eventos: recibe el cuerpo de un mensaje (el sobre común en JSON) y lo aplica.
 *
 * <p>No depende del transporte. El listener de SQS solo llama a {@link #consume(String)} y deja que una
 * excepción devuelva el mensaje a la cola: tras tres intentos va a la DLQ (ADR 0002).
 */
@Component
public class EventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(EventConsumer.class);

    private final EventTranslator translator;
    private final TelemetryEventHandler handler;

    EventConsumer(JsonMapper json, TelemetryEventHandler handler) {
        this.translator = new EventTranslator(json);
        this.handler = handler;
    }

    /**
     * Trata un mensaje.
     *
     * @throws UnsupportedEventException si el mensaje no es un sobre válido o su versión no se entiende
     * @throws RuntimeException          si la aplicación lo rechaza; el mensaje se reintenta
     */
    public void consume(String message) {
        EventTranslator.Translated translated;
        try {
            translated = translator.translate(message);
        } catch (UnsupportedEventException e) {
            LOG.warn("Rejected message: {}", e.getMessage());
            throw e;
        }
        translated.correlationId().ifPresent(id -> MDC.put(CorrelationId.MDC_KEY, id.toString()));
        try {
            if (translated.action().isEmpty()) {
                LOG.info("Ignored {} {}: this service does not consume it", translated.eventType(),
                        translated.eventId());
                return;
            }
            boolean applied = translated.action().get().test(handler);
            LOG.info("{} {} {}", applied ? "Applied" : "Discarded duplicate", translated.eventType(),
                    translated.eventId());
        } catch (RuntimeException e) {
            // El error que registra después Spring Cloud AWS ya no tiene la correlación del evento: se deja aquí
            // una línea con ella para poder seguir el flujo en los logs. WARN porque el reintento puede salir bien.
            LOG.warn("Failed {} {}: {}", translated.eventType(), translated.eventId(), e.getMessage());
            throw e;
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }
}
