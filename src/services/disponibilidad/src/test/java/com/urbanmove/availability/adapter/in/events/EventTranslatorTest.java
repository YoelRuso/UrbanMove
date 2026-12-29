package com.urbanmove.availability.adapter.in.events;

import com.urbanmove.availability.application.port.in.ResourceEvent;
import com.urbanmove.availability.contract.Contracts;
import com.urbanmove.availability.domain.ResourceType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Traduce los ejemplos de src/contracts/events/examples: si el contrato cambia, este test lo detecta. */
class EventTranslatorTest {

    private final EventTranslator translator = new EventTranslator(JsonMapper.builder().build());

    @ParameterizedTest
    @ValueSource(strings = {"VehiclePurchased", "VehicleReserved", "ReservationCancelled", "ReservationExpired",
            "RideStarted", "RideFinished"})
    void translatesEveryContractExampleThatChangesTheState(String eventType) {
        EventTranslator.Translated translated = translator.translate(Contracts.eventExample(eventType));

        assertThat(translated.eventType()).isEqualTo(eventType);
        assertThat(translated.correlationId()).isPresent();
        assertThat(translated.event()).get().satisfies(event -> {
            assertThat(event.eventType()).isEqualTo(eventType);
            assertThat(event.eventId()).isEqualTo(translated.eventId());
        });
    }

    @Test
    void readsTheFieldsEachEventNeeds() {
        var purchased = (ResourceEvent.VehiclePurchased) translator
                .translate(Contracts.eventExample("VehiclePurchased")).event().orElseThrow();
        assertThat(purchased.type()).isIn(ResourceType.BIKE, ResourceType.SCOOTER);
        assertThat(purchased.initialZone()).isNotNull();

        var finished = (ResourceEvent.RideFinished) translator
                .translate(Contracts.eventExample("RideFinished")).event().orElseThrow();
        assertThat(finished.destination().value()).isEqualTo(UUID.fromString("22223333-4444-4555-8666-777788889999"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"VehicleBatteryLow", "VehicleWithdrawnForMaintenance", "VehicleReturnedToService",
            "UserRegistered"})
    void eventsWithoutAnAgreedTransitionAreNotTranslated(String eventType) {
        EventTranslator.Translated translated = translator.translate(Contracts.eventExample(eventType));

        assertThat(translated.event()).isEmpty();
    }

    @Test
    void ignoresFieldsItDoesNotKnow() {
        String withExtra = Contracts.eventExample("VehicleReserved")
                .replace("\"payload\": {", "\"payload\": {\"newField\": 1,");

        assertThat(translator.translate(withExtra).event()).isPresent();
    }

    @Test
    void rejectsAnUnsupportedSchemaVersion() {
        String v2 = Contracts.eventExample("VehicleReserved").replace("\"schemaVersion\": 1", "\"schemaVersion\": 2");

        assertThatThrownBy(() -> translator.translate(v2)).isInstanceOf(UnsupportedEventException.class)
                .hasMessageContaining("schemaVersion 2");
    }

    @Test
    void rejectsMessagesThatAreNotAValidEnvelope() {
        assertThatThrownBy(() -> translator.translate("not json")).isInstanceOf(UnsupportedEventException.class);
        assertThatThrownBy(() -> translator.translate("{\"eventType\":\"VehicleReserved\"}"))
                .isInstanceOf(UnsupportedEventException.class);
        String badId = Contracts.eventExample("VehicleReserved").replaceFirst("\"resourceId\": \"[^\"]+\"",
                "\"resourceId\": \"nope\"");
        assertThatThrownBy(() -> translator.translate(badId)).isInstanceOf(UnsupportedEventException.class)
                .hasMessageContaining("resourceId");
    }
}
