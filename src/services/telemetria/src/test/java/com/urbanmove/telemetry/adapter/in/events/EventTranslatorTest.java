package com.urbanmove.telemetry.adapter.in.events;

import com.urbanmove.telemetry.application.port.in.InitializeTelemetryCommand;
import com.urbanmove.telemetry.application.port.in.RechargeVehicleCommand;
import com.urbanmove.telemetry.application.port.in.RegisterInspectionCommand;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.in.RelocateVehicleCommand;
import com.urbanmove.telemetry.contract.Contracts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Traduce los ejemplos de src/contracts/events/examples: si el contrato cambia, este test lo detecta. */
class EventTranslatorTest {

    private static final UUID RESOURCE = UUID.fromString("f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f");
    private static final UUID ZONE_A = UUID.fromString("11112222-3333-4444-5555-666677778888");
    private static final UUID ZONE_B = UUID.fromString("22223333-4444-4555-8666-777788889999");
    private static final Instant AT = Instant.parse("2026-12-02T09:15:30Z");

    private final EventTranslator translator = new EventTranslator(JsonMapper.builder().build());

    private Object command(String message) {
        RecordingHandler handler = new RecordingHandler();
        translator.translate(message).action().orElseThrow().test(handler);
        return handler.commands.getFirst();
    }

    private static UUID eventId(String suffix) {
        return UUID.fromString("7b0f6f0e-3f2e-4a58-9d4a-0000000000" + suffix);
    }

    @Test
    void aPurchaseInitializesTheResource() {
        assertThat(command(Contracts.eventExample("VehiclePurchased")))
                .isEqualTo(new InitializeTelemetryCommand(eventId("01"), RESOURCE, ZONE_A, AT));
    }

    @Test
    void aFinishedRideIsRegistered() {
        assertThat(command(Contracts.eventExample("RideFinished")))
                .isEqualTo(new RegisterRideCommand(eventId("06"), RESOURCE, ZONE_A, ZONE_B, 720, AT));
    }

    @Test
    void aRechargeLeavesTheBatteryFull() {
        assertThat(command(Contracts.eventExample("MaintenanceTaskFinished")))
                .isEqualTo(new RechargeVehicleCommand(eventId("17"), RESOURCE, 100, AT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"REPAIR", "INSPECTION"})
    void aRepairOrInspectionResetsTheUses(String taskType) {
        String message = Contracts.eventExample("MaintenanceTaskFinished").replace("RECHARGE", taskType);

        assertThat(command(message)).isEqualTo(new RegisterInspectionCommand(eventId("17"), RESOURCE, AT));
    }

    @Test
    void aRelocationMovesTheResourceToTheDestinationZone() {
        assertThat(command(Contracts.eventExample("VehicleRelocated")))
                .isEqualTo(new RelocateVehicleCommand(eventId("19"), RESOURCE, ZONE_A, AT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"RideStarted", "MaintenanceTaskStarted", "MaintenanceOrderCreated",
            "RelocationOrderCompleted", "VehicleReturnedToService"})
    void otherEventsOfTheSameTopicsAreNotConsumed(String eventType) {
        assertThat(translator.translate(Contracts.eventExample(eventType)).action()).isEmpty();
    }

    @Test
    void ignoresFieldsItDoesNotKnow() {
        String withExtra = Contracts.eventExample("RideFinished")
                .replace("\"payload\": {", "\"payload\": {\"newField\": 1,");

        assertThat(translator.translate(withExtra).action()).isPresent();
    }

    @Test
    void rejectsMessagesThatCannotBeTreated() {
        String ride = Contracts.eventExample("RideFinished");

        assertRejected("not json", "JSON");
        assertRejected("{\"eventType\":\"RideFinished\"}", "eventId");
        assertRejected(ride.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"), "schemaVersion 2");
        assertRejected(ride.replace("\"durationSeconds\": 720", "\"durationSeconds\": -1"), "durationSeconds");
        assertRejected(ride.replace("2026-12-02T09:15:30Z", "ayer"), "occurredAt");
        assertRejected(ride.replace(RESOURCE.toString(), "nope"), "resourceId");
        assertRejected(Contracts.eventExample("MaintenanceTaskFinished").replace("RECHARGE", "PAINT"), "PAINT");
    }

    private void assertRejected(String message, String reason) {
        assertThatThrownBy(() -> translator.translate(message))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining(reason);
    }
}
