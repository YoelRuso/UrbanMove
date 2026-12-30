package com.urbanmove.maintenance.adapter.in.events;

import com.urbanmove.maintenance.application.port.in.MaintenanceNeedHandler;
import com.urbanmove.maintenance.config.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Adaptador de entrada de eventos: recibe el cuerpo de un mensaje (el sobre común en JSON) y lo aplica.
 *
 * <p>No depende del transporte: el listener de SQS llama a {@link #consume(String)} y deja que una excepción
 * devuelva el mensaje a la cola. Tras tres intentos va a la DLQ (ADR 0002).
 */
@Component
public class EventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(EventConsumer.class);

    private final EventTranslator translator;
    private final MaintenanceNeedHandler handler;

    EventConsumer(JsonMapper json, MaintenanceNeedHandler handler) {
        this.translator = new EventTranslator(json);
        this.handler = handler;
    }

    /**
     * Trata un mensaje.
     *
     * @throws UnsupportedEventException si el mensaje no es un sobre válido o su versión no se entiende
     * @throws RuntimeException          si no se ha podido aplicar; el mensaje se reintenta
     */
    public void consume(String message) {
        EventTranslator.Translated translated;
        try {
            translated = translator.translate(message);
        } catch (UnsupportedEventException e) {
            LOG.warn("Rejected message: {}", e.getMessage());
            throw e;
        }
        // La orden que se abra lleva la misma correlación que el evento que la provoca.
        translated.correlationId().ifPresent(id -> MDC.put(CorrelationId.MDC_KEY, id.toString()));
        try {
            if (translated.need().isEmpty()) {
                LOG.info("Ignored {} {}: this service does not consume it", translated.eventType(),
                        translated.eventId());
                return;
            }
            MaintenanceNeedHandler.Result result = handler.handle(translated.need().get());
            LOG.info("{} {}: {}", translated.eventType(), translated.eventId(), result);
        } catch (RuntimeException e) {
            // Spring Cloud AWS registra después el error, pero ya sin la correlación. WARN porque se reintenta.
            LOG.warn("Failed {} {}: {}", translated.eventType(), translated.eventId(), e.getMessage());
            throw e;
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }
}
