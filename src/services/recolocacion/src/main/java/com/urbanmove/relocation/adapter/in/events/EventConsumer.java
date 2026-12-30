package com.urbanmove.relocation.adapter.in.events;

import com.urbanmove.relocation.application.port.in.DemandHotspotHandler;
import com.urbanmove.relocation.config.CorrelationId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class EventConsumer {

    private static final Logger LOG = LoggerFactory.getLogger(EventConsumer.class);

    private final EventTranslator translator;
    private final DemandHotspotHandler handler;

    EventConsumer(JsonMapper json, DemandHotspotHandler handler) {
        this.translator = new EventTranslator(json);
        this.handler = handler;
    }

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
                LOG.info("Ignored {} {}: this service does not consume it", translated.eventType(),
                        translated.eventId());
                return;
            }
            DemandHotspotHandler.Result result = handler.handle(translated.event().get());
            LOG.info("{} {}: {}", translated.eventType(), translated.eventId(), result);
        } catch (RuntimeException e) {
            // El listener ya no tendrá la correlación cuando programe el reintento.
            LOG.warn("Failed {} {}: {}", translated.eventType(), translated.eventId(), e.getMessage());
            throw e;
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }
}
