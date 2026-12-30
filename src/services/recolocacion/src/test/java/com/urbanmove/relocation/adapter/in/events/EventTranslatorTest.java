package com.urbanmove.relocation.adapter.in.events;

import com.urbanmove.relocation.application.port.in.DemandHotspotDetected;
import com.urbanmove.relocation.contract.Contracts;
import com.urbanmove.relocation.contract.HotspotExample;
import com.urbanmove.relocation.domain.ResourceType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventTranslatorTest {

    private final EventTranslator translator = new EventTranslator(JsonMapper.builder().build());

    @Test
    void readsTheContractExampleAndIgnoresUnknownFields() {
        String example = HotspotExample.message();
        Contracts.assertValidEvent("DemandHotspotDetected", example);
        EventTranslator.Translated translated = translator.translate(example.replace("\"demand\"", "\"extra\":1,\"demand\""));
        DemandHotspotDetected event = translated.event().orElseThrow();

        assertThat(event.eventId()).isEqualTo(translated.eventId());
        assertThat(event.zoneId()).isEqualTo(UUID.fromString("11112222-3333-4444-5555-666677778888"));
        assertThat(event.resourceType()).contains(ResourceType.BIKE);
        assertThat(event.suggestedFromZoneId()).contains(UUID.fromString("22223333-4444-4555-8666-777788889999"));
        assertThat(event.suggestedQuantity()).contains(4);
        assertThat(translated.correlationId()).contains(UUID.fromString("c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f"));
    }

    @Test
    void acceptsHotspotsWithoutAProposal() {
        String message = HotspotExample.message().replace("resourceType", "unusedType")
                .replace("suggestedFromZoneId", "unusedZone").replace("suggestedQuantity", "unusedQuantity");
        DemandHotspotDetected event = translator.translate(message).event().orElseThrow();
        assertThat(event.resourceType()).isEmpty();
        assertThat(event.suggestedFromZoneId()).isEmpty();
        assertThat(event.suggestedQuantity()).isEmpty();
    }

    @Test
    void rejectsUnsupportedVersionsAndMalformedProposals() {
        String example = HotspotExample.message();
        assertThatThrownBy(() -> translator.translate(example.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("schemaVersion 2");
        assertThatThrownBy(() -> translator.translate(example.replace("BIKE", "CAR")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("resourceType");
        assertThatThrownBy(() -> translator.translate(example.replace("\"suggestedQuantity\": 4", "\"suggestedQuantity\": 0")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("suggestedQuantity");
        assertThatThrownBy(() -> translator.translate(example.replace("11112222", "wrong")))
                .isInstanceOf(UnsupportedEventException.class).hasMessageContaining("zoneId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "{}", "{\"eventType\":\"DemandHotspotDetected\"}"})
    void rejectsInvalidEnvelopes(String message) {
        assertThatThrownBy(() -> translator.translate(message)).isInstanceOf(UnsupportedEventException.class);
    }
}
