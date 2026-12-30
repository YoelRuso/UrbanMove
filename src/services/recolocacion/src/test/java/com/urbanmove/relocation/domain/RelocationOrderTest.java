package com.urbanmove.relocation.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RelocationOrderTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final UUID FROM = UUID.randomUUID();
    private static final UUID TO = UUID.randomUUID();
    private static final UUID WORKER = UUID.randomUUID();

    private static RelocationOrder open(int quantity) {
        return RelocationOrder.open(FROM, TO, ResourceType.BIKE, quantity, RelocationOrigin.MANUAL, NOW);
    }

    @Test
    void keepsTheRequestedQuantityAndAnnouncesOnlyTheResourcesActuallyMoved() {
        RelocationOrder open = open(3);
        RelocationOrder assigned = open.assign(UUID.randomUUID()).assign(WORKER);
        RelocationOrder started = assigned.start(NOW.plusSeconds(5));
        List<UUID> resources = new ArrayList<>(List.of(UUID.randomUUID(), UUID.randomUUID()));
        RelocationOrder completed = started.complete(resources, NOW.plusSeconds(60));

        assertThat(open.status()).isEqualTo(RelocationStatus.OPEN);
        assertThat(open.assigneeId()).isNull();
        assertThat(open.creationEvent().payload()).containsEntry("quantity", 3);
        assertThat(assigned.assigneeId()).isEqualTo(WORKER);
        assertThat(completed.asCreated()).isEqualTo(open);
        assertThat(completed.quantity()).isEqualTo(3);
        assertThat(completed.startedAt()).isEqualTo(NOW.plusSeconds(5));
        assertThat(completed.closedAt()).isEqualTo(NOW.plusSeconds(60));
        List<DomainEvent> events = completed.completionEvents();
        assertThat(events).extracting(DomainEvent::type)
                .containsExactly("RelocationOrderCompleted", "VehicleRelocated", "VehicleRelocated");
        assertThat(events.getFirst().payload()).containsEntry("quantity", 2).containsEntry("fromZoneId", FROM)
                .containsEntry("toZoneId", TO).containsEntry("resourceType", ResourceType.BIKE);
        assertThat(events.subList(1, 3)).extracting(event -> event.payload().get("resourceId"))
                .containsExactlyElementsOf(resources);
        resources.clear();
        assertThat(completed.movedResourceIds()).hasSize(2);
        assertThatThrownBy(() -> completed.movedResourceIds().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void cancelsOnlyBeforeStartingAndNeverReopensClosedOrders() {
        RelocationOrder open = open(1);
        RelocationOrder assigned = open.assign(WORKER);
        RelocationOrder started = assigned.start(NOW);
        RelocationOrder completed = started.complete(List.of(UUID.randomUUID()), NOW);
        assertThat(open.cancel(NOW).status()).isEqualTo(RelocationStatus.CANCELLED);
        assertThat(assigned.cancel(NOW).assigneeId()).isEqualTo(WORKER);
        assertThatThrownBy(() -> open.start(NOW)).isInstanceOf(InvalidTransitionException.class);
        assertThatThrownBy(() -> assigned.complete(List.of(UUID.randomUUID()), NOW))
                .isInstanceOf(InvalidTransitionException.class);
        for (RelocationOrder order : List.of(started, completed, open.cancel(NOW))) {
            assertThatThrownBy(() -> order.assign(WORKER)).isInstanceOf(InvalidTransitionException.class);
            assertThatThrownBy(() -> order.cancel(NOW)).isInstanceOf(InvalidTransitionException.class);
            assertThatThrownBy(() -> order.start(NOW)).isInstanceOf(InvalidTransitionException.class);
        }
        assertThatThrownBy(() -> completed.complete(List.of(UUID.randomUUID()), NOW))
                .isInstanceOf(InvalidTransitionException.class);
    }

    @Test
    void rejectsEqualZonesAndInvalidResourceLists() {
        assertThatThrownBy(() -> RelocationOrder.open(TO, TO, ResourceType.BIKE, 1, RelocationOrigin.MANUAL, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        RelocationOrder order = open(2).assign(WORKER).start(NOW);
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> order.complete(List.of(), NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> order.complete(List.of(id, id), NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> order.complete(List.of(id, UUID.randomUUID(), UUID.randomUUID()), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 51})
    void rejectsInvalidQuantities(int quantity) {
        assertThatThrownBy(() -> open(quantity)).isInstanceOf(IllegalArgumentException.class);
    }
}
