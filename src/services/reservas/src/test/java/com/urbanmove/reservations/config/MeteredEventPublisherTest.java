package com.urbanmove.reservations.config;

import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.domain.ReservationEvent;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba que {@link MeteredEventPublisher} solo cuenta creaciones de reserva con su etiqueta. */
class MeteredEventPublisherTest {

    @Test
    void countsOnlyVehicleReservedWithServiceTag() {
        List<ReservationEvent> forwarded = new ArrayList<>();
        EventPublisher delegate = forwarded::add;
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MeteredEventPublisher metered = new MeteredEventPublisher(delegate, registry);

        assertThat(registry.get("reservations_created_total").tag("service", "reservas").counter().count()).isZero();

        metered.publish(event(ReservationEvent.VEHICLE_RESERVED));
        metered.publish(event(ReservationEvent.RESERVATION_CANCELLED));
        metered.publish(event(ReservationEvent.RESERVATION_EXPIRED));

        assertThat(forwarded).hasSize(3);
        assertThat(registry.get("reservations_created_total").tag("service", "reservas").counter().count())
                .isEqualTo(1.0);
    }

    private static ReservationEvent event(String type) {
        Instant now = Instant.parse("2026-12-16T10:00:00Z");
        return new ReservationEvent(type, new ReservationId(UUID.randomUUID()), new UserId(UUID.randomUUID()),
                new ResourceId(UUID.randomUUID()), new ZoneRef(UUID.randomUUID()), now.plusSeconds(900), now);
    }
}
