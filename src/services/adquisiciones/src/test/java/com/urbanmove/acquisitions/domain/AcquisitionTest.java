package com.urbanmove.acquisitions.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AcquisitionTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final UUID ZONE = UUID.randomUUID();

    private static Acquisition register(String model, int quantity, Instant purchasedAt) {
        return Acquisition.register(ResourceType.BIKE, model, quantity, ZONE, purchasedAt,
                new UserId(UUID.randomUUID()), NOW);
    }

    @Test
    void givesEachResourceItsOwnIdentifierAndEvent() {
        Acquisition acquisition = register("Urban 3", 3, NOW.minusSeconds(60));

        assertThat(acquisition.resourceIds()).hasSize(3).doesNotHaveDuplicates();
        List<DomainEvent> events = acquisition.purchaseEvents();
        assertThat(events).extracting(DomainEvent::type).containsOnly("VehiclePurchased");
        assertThat(events).extracting(e -> e.payload().get("resourceId"))
                .containsExactlyElementsOf(acquisition.resourceIds());
        assertThat(events.getFirst().payload()).containsEntry("model", "Urban 3").containsEntry("initialZoneId", ZONE)
                .containsEntry("purchasedAt", NOW.minusSeconds(60));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 101})
    void rejectsAnInvalidQuantity(int quantity) {
        assertThatThrownBy(() -> register("Urban 3", quantity, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAFuturePurchaseAndABlankModel() {
        assertThatThrownBy(() -> register("Urban 3", 1, NOW.plusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> register(" ", 1, NOW)).isInstanceOf(IllegalArgumentException.class);
    }
}
