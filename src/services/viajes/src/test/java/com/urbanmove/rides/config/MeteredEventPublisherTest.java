package com.urbanmove.rides.config;

import com.urbanmove.rides.application.port.out.EventPublisher;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideEvent;
import com.urbanmove.rides.domain.Tariff;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba que {@link MeteredEventPublisher} registra e incrementa las métricas de viajes. */
class MeteredEventPublisherTest {

    @Test
    void countsStartedAndFinishedRidesWithServiceTag() {
        List<RideEvent> forwarded = new ArrayList<>();
        EventPublisher delegate = forwarded::add;
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MeteredEventPublisher metered = new MeteredEventPublisher(delegate, registry);

        assertThat(registry.get("rides_started_total").tag("service", "viajes").counter().count()).isZero();
        assertThat(registry.get("rides_finished_total").tag("service", "viajes").counter().count()).isZero();

        Instant start = Instant.parse("2026-12-16T10:00:00Z");
        Ride ride = Ride.start(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()), Optional.empty(),
                new ZoneId(UUID.randomUUID()), start);
        metered.publish(RideEvent.started(ride));
        ride.finish(new ZoneId(UUID.randomUUID()), start.plusSeconds(120), new Tariff(new Money(new BigDecimal("0.20"), "EUR")));
        metered.publish(RideEvent.finished(ride));

        assertThat(forwarded).hasSize(2);
        assertThat(registry.get("rides_started_total").tag("service", "viajes").counter().count()).isEqualTo(1.0);
        assertThat(registry.get("rides_finished_total").tag("service", "viajes").counter().count()).isEqualTo(1.0);
    }
}
