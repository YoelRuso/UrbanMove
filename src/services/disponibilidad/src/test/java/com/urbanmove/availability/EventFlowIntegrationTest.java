package com.urbanmove.availability;

import com.urbanmove.availability.adapter.in.events.EventConsumer;
import com.urbanmove.availability.adapter.in.events.UnsupportedEventException;
import com.urbanmove.availability.application.ResourceNotFoundException;
import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.application.port.in.Requester;
import com.urbanmove.availability.application.port.in.Role;
import com.urbanmove.availability.contract.Contracts;
import com.urbanmove.availability.domain.InvalidTransitionException;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceState;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Flujo de usuario de punta a punta dentro del servicio: mensajes con el sobre común, transacción,
 * PostgreSQL y lectura. Usa los ejemplos del contrato cambiando el recurso y el eventId.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EventFlowIntegrationTest {

    private static final Requester SYSTEM = new Requester(UUID.randomUUID(), Set.of(Role.SYSTEM));
    private static final String EXAMPLE_RESOURCE = "f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f";
    private static final String EXAMPLE_ORIGIN_ZONE = "11112222-3333-4444-5555-666677778888";
    private static final String EXAMPLE_DEST_ZONE = "22223333-4444-4555-8666-777788889999";

    @Autowired
    EventConsumer consumer;

    @Autowired
    AvailabilityQueries queries;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MeterRegistry meterRegistry;

    private final UUID resource = UUID.randomUUID();

    /** El ejemplo del contrato para este recurso y con un eventId nuevo. */
    private String event(String eventType) {
        String example = Contracts.eventExample(eventType).replaceFirst("\"eventId\": \"[^\"]+\"",
                "\"eventId\": \"" + UUID.randomUUID() + "\"");
        assertThat(example).as("el ejemplo de %s usa el recurso de siempre", eventType).contains(EXAMPLE_RESOURCE);
        return example.replace(EXAMPLE_RESOURCE, resource.toString());
    }

    private Resource current() {
        return queries.get(new ResourceId(resource), SYSTEM);
    }

    @Test
    void followsTheUserFlowAndDiscardsRepeatedMessages() {
        consumer.consume(event("VehiclePurchased"));
        assertThat(current().state()).isEqualTo(ResourceState.AVAILABLE);

        String reserved = event("VehicleReserved");
        consumer.consume(reserved);
        consumer.consume(reserved);
        assertThat(current().state()).isEqualTo(ResourceState.RESERVED);

        consumer.consume(event("RideStarted"));
        assertThat(current().state()).isEqualTo(ResourceState.IN_USE);

        consumer.consume(event("RideFinished"));
        assertThat(current().state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(current().zone().value()).isEqualTo(UUID.fromString("22223333-4444-4555-8666-777788889999"));
        assertThat(current().version()).isEqualTo(3);
    }

    @Test
    void aRejectedEventLeavesNoTraceSoItCanBeRetried() {
        String reserved = event("VehicleReserved");
        UUID eventId = UUID.fromString(reserved.replaceFirst("(?s).*\"eventId\": \"([^\"]+)\".*", "$1"));

        assertThatThrownBy(() -> consumer.consume(reserved)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(processed(eventId)).as("rollback of processed_event").isZero();

        consumer.consume(event("VehiclePurchased"));
        consumer.consume(reserved);
        assertThat(current().state()).isEqualTo(ResourceState.RESERVED);
        assertThat(processed(eventId)).isEqualTo(1);
    }

    @Test
    void invalidTransitionsAndUnknownVersionsFail() {
        consumer.consume(event("VehiclePurchased"));

        assertThatThrownBy(() -> consumer.consume(event("RideFinished"))).isInstanceOf(InvalidTransitionException.class);
        assertThatThrownBy(() -> consumer.consume(event("VehicleReserved").replace("\"schemaVersion\": 1",
                "\"schemaVersion\": 2"))).isInstanceOf(UnsupportedEventException.class);
        assertThat(current().state()).isEqualTo(ResourceState.AVAILABLE);
    }

    @Test
    void followsTheMaintenanceFlowFromLowBatteryToTheStreet() {
        consumer.consume(event("VehiclePurchased"));

        consumer.consume(event("VehicleBatteryLow"));
        assertThat(current().state()).isEqualTo(ResourceState.LOW_BATTERY);

        consumer.consume(event("VehicleWithdrawnForMaintenance"));
        assertThat(current().state()).isEqualTo(ResourceState.WITHDRAWN);

        consumer.consume(event("MaintenanceTaskStarted"));
        assertThat(current().state()).isEqualTo(ResourceState.CHARGING);

        consumer.consume(event("MaintenanceTaskFinished"));
        assertThat(current().state()).isEqualTo(ResourceState.READY_FOR_SERVICE);

        consumer.consume(event("VehicleReturnedToService"));
        assertThat(current().state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(current().version()).isEqualTo(5);
    }

    @Test
    void aCancellationIsComparedWithTheDateOfTheWarning() {
        String at = "2026-12-02T09:15:30Z";
        consumer.consume(event("VehiclePurchased"));
        consumer.consume(event("VehicleBatteryLow").replace(at, "2026-12-02T09:15:30.123456789Z"));

        consumer.consume(event("MaintenanceOrderCancelled").replace(at, "2026-12-02T09:15:30.123456789Z"));
        assertThat(current().state()).isEqualTo(ResourceState.LOW_BATTERY);

        consumer.consume(event("MaintenanceOrderCancelled").replace(at, "2026-12-02T10:16:00+01:00"));
        assertThat(current().state()).isEqualTo(ResourceState.AVAILABLE);
    }

    @Test
    void anIgnoredEventCountsAsProcessedAndDoesNotTouchTheResource() {
        consumer.consume(event("VehiclePurchased"));
        String cancelled = event("MaintenanceOrderCancelled");
        UUID eventId = UUID.fromString(cancelled.replaceFirst("(?s).*\"eventId\": \"([^\"]+)\".*", "$1"));

        consumer.consume(cancelled);

        assertThat(processed(eventId)).isEqualTo(1);
        assertThat(current().version()).isZero();
    }

    @Test
    void updatesAvailableResourcesMetricPerZone() {
        UUID originZone = UUID.randomUUID();
        UUID destinationZone = UUID.randomUUID();

        consumer.consume(event("VehiclePurchased")
                .replace(EXAMPLE_ORIGIN_ZONE, originZone.toString()));
        assertThat(availableInZone(originZone)).isEqualTo(1.0);

        consumer.consume(event("VehicleReserved"));
        assertThat(availableInZone(originZone)).isZero();

        consumer.consume(event("RideStarted"));
        consumer.consume(event("RideFinished")
                .replace(EXAMPLE_ORIGIN_ZONE, originZone.toString())
                .replace(EXAMPLE_DEST_ZONE, destinationZone.toString()));
        assertThat(availableInZone(originZone)).isZero();
        assertThat(availableInZone(destinationZone)).isEqualTo(1.0);
    }

    private double availableInZone(UUID zoneId) {
        return meterRegistry.get("resources_available")
                .tag("service", "disponibilidad")
                .tag("zone", zoneId.toString())
                .gauge()
                .value();
    }

    private long processed(UUID eventId) {
        return jdbc.sql("SELECT COUNT(*) FROM processed_event WHERE event_id = :id").param("id", eventId)
                .query(Long.class).single();
    }
}
