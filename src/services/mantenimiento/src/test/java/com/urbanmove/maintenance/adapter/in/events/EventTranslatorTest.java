package com.urbanmove.maintenance.adapter.in.events;

import com.urbanmove.maintenance.application.port.in.MaintenanceNeed;
import com.urbanmove.maintenance.contract.Contracts;
import com.urbanmove.maintenance.domain.MaintenanceReason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Lee los ejemplos de los contratos, así que un cambio en ellos que no se siga aquí hace fallar los tests. */
class EventTranslatorTest {

    private static final UUID RESOURCE = UUID.fromString("f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f");

    private final EventTranslator translator = new EventTranslator(JsonMapper.builder().build());

    private MaintenanceNeed need(String message) {
        return translator.translate(message).need().orElseThrow();
    }

    @Test
    void readsTheTwoEventsOfTheDetectionLambda() {
        assertThat(need(Contracts.eventExample("VehicleBatteryLow")))
                .returns(RESOURCE, MaintenanceNeed::resourceId)
                .returns(MaintenanceReason.LOW_BATTERY, MaintenanceNeed::reason);
        String required = Contracts.eventExample("MaintenanceRequired");
        assertThat(need(required)).returns(RESOURCE, MaintenanceNeed::resourceId)
                .returns(MaintenanceReason.BREAKDOWN, MaintenanceNeed::reason);
        assertThat(need(required.replace("BREAKDOWN", "EXCESSIVE_USE")).reason())
                .isEqualTo(MaintenanceReason.EXCESSIVE_USE);
    }

    @Test
    void ignoresOtherEvents() {
        assertThat(translator.translate(Contracts.eventExample("RideFinished")).need()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{}", "[]"})
    void rejectsWhatIsNotAnEnvelope(String message) {
        assertThatThrownBy(() -> translator.translate(message)).isInstanceOf(UnsupportedEventException.class);
    }

    @Test
    void rejectsUnknownVersionsAndReasons() {
        String required = Contracts.eventExample("MaintenanceRequired");

        assertThatThrownBy(() -> translator.translate(required.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("schemaVersion 2");
        assertThatThrownBy(() -> translator.translate(required.replace("BREAKDOWN", "MANUAL")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("MANUAL");
    }
}
