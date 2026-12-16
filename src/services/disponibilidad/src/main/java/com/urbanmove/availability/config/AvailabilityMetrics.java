package com.urbanmove.availability.config;

import com.urbanmove.availability.application.port.out.ResourceRepository;
import com.urbanmove.availability.domain.ZoneId;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Expone la métrica {@code resources_available} por zona (docs/06-estandares/logs-y-observabilidad.md).
 * Se inicializa al arrancar el servicio y se refresca tras confirmar cada evento que cambia el estado.
 */
@Component
class AvailabilityMetrics {

    private final ResourceRepository resources;
    private final MultiGauge gauge;

    AvailabilityMetrics(ResourceRepository resources, MeterRegistry registry) {
        this.resources = Objects.requireNonNull(resources, "resources");
        Objects.requireNonNull(registry, "registry");
        this.gauge = MultiGauge.builder("resources_available")
                .description("Available resources by zone")
                .tag("service", "disponibilidad")
                .register(registry);
    }

    @EventListener(ApplicationReadyEvent.class)
    void refresh() {
        Map<ZoneId, Long> counts = resources.countAvailableByZone();
        List<MultiGauge.Row<?>> rows = new ArrayList<>(counts.size());
        for (Map.Entry<ZoneId, Long> entry : counts.entrySet()) {
            rows.add(MultiGauge.Row.of(Tags.of("zone", entry.getKey().value().toString()), entry.getValue()));
        }
        gauge.register(rows, true);
    }
}
