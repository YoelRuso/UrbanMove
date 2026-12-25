package com.urbanmove.inventory.adapter.in.events;

import com.urbanmove.inventory.application.port.in.VehiclePurchased;
import com.urbanmove.inventory.contract.Contracts;
import com.urbanmove.inventory.domain.ResourceType;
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

    private final EventTranslator translator = new EventTranslator(JsonMapper.builder().build());

    @Test
    void translatesTheVehiclePurchasedExampleOfTheContract() {
        EventTranslator.Translated translated = translator.translate(Contracts.eventExample("VehiclePurchased"));

        assertThat(translated.eventType()).isEqualTo("VehiclePurchased");
        assertThat(translated.correlationId()).isPresent();
        VehiclePurchased event = translated.event().orElseThrow();
        assertThat(event.eventId()).isEqualTo(translated.eventId());
        assertThat(event.resourceId().value()).isEqualTo(UUID.fromString("f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f"));
        assertThat(event.type()).isEqualTo(ResourceType.SCOOTER);
        assertThat(event.model()).isEqualTo("S-200");
        assertThat(event.purchasedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"VehicleReserved", "RideFinished", "VehicleBatteryLow", "UserRegistered"})
    void eventsThatInventoryDoesNotConsumeAreNotTranslated(String eventType) {
        EventTranslator.Translated translated = translator.translate(Contracts.eventExample(eventType));

        assertThat(translated.eventType()).isEqualTo(eventType);
        assertThat(translated.event()).isEmpty();
    }

    @Test
    void ignoresFieldsItDoesNotKnow() {
        String withExtra = Contracts.eventExample("VehiclePurchased")
                .replace("\"payload\": {", "\"payload\": {\"newField\": 1,");

        assertThat(translator.translate(withExtra).event()).isPresent();
    }

    @Test
    void rejectsAnUnsupportedSchemaVersion() {
        String v2 = Contracts.eventExample("VehiclePurchased").replace("\"schemaVersion\": 1", "\"schemaVersion\": 2");

        assertThatThrownBy(() -> translator.translate(v2)).isInstanceOf(UnsupportedEventException.class)
                .hasMessageContaining("schemaVersion 2");
    }

    @Test
    void rejectsAPayloadThatBreaksTheContract() {
        String example = Contracts.eventExample("VehiclePurchased");

        assertThatThrownBy(() -> translator.translate(example.replace("\"SCOOTER\"", "\"CAR\"")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("resourceType");
        assertThatThrownBy(() -> translator.translate(example.replace("\"S-200\"", "\"  \"")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("model");
        assertThatThrownBy(() -> translator.translate(example.replace("2026-12-01T10:00:00Z", "yesterday")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("purchasedAt");
        assertThatThrownBy(() -> translator.translate(example.replaceFirst("\"resourceId\": \"[^\"]+\"",
                "\"resourceId\": \"nope\""))).isInstanceOf(UnsupportedEventException.class)
                .hasMessageContaining("resourceId");
    }

    @Test
    void rejectsMessagesThatAreNotAValidEnvelope() {
        assertThatThrownBy(() -> translator.translate("not json")).isInstanceOf(UnsupportedEventException.class);
        assertThatThrownBy(() -> translator.translate("{\"eventType\":\"VehiclePurchased\"}"))
                .isInstanceOf(UnsupportedEventException.class);
    }
}
