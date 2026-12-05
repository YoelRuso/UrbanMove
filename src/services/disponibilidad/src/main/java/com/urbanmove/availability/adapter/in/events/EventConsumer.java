package com.urbanmove.availability.adapter.in.events;

import com.urbanmove.availability.application.port.in.ResourceEventHandler;
import com.urbanmove.availability.config.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de entrada de eventos: recibe el cuerpo de un mensaje (el sobre común en JSON) y lo aplica.
 *
 * <p>No depende del transporte. El listener de SQS, aún sin hacer, solo tendrá que llamar a
 * {@link #consume(String)} y dejar que una excepción devuelva el mensaje a la cola: tras tres intentos va a
 * la DLQ (ADR 0002).
 */
@Component
public class EventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(EventConsumer.class);

    private final EventTranslator translator;
    private final ResourceEventHandler handler;

    EventConsumer(JsonMapper json, ResourceEventHandler handler) {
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
            if (translated.event().isEmpty()) {
                String reason = EventTranslator.PENDING_TRANSITIONS.contains(translated.eventType())
                        ? "its transition is still pending" : "this service does not consume it";
                LOG.info("Ignored {} {}: {}", translated.eventType(), translated.eventId(), reason);
                return;
            }
            boolean applied = handler.handle(translated.event().get());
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
