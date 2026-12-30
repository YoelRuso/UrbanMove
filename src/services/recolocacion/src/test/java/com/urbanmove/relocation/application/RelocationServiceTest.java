package com.urbanmove.relocation.application;

import com.urbanmove.relocation.application.port.in.CreateOrderCommand;
import com.urbanmove.relocation.application.port.in.DemandHotspotDetected;
import com.urbanmove.relocation.application.port.in.DemandHotspotHandler.Result;
import com.urbanmove.relocation.application.port.in.PageQuery;
import com.urbanmove.relocation.application.port.in.PageResult;
import com.urbanmove.relocation.application.port.in.Requester;
import com.urbanmove.relocation.application.port.in.Role;
import com.urbanmove.relocation.application.port.out.IdempotencyKeys;
import com.urbanmove.relocation.application.port.out.RelocationOrderRepository;
import com.urbanmove.relocation.domain.DomainEvent;
import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationOrigin;
import com.urbanmove.relocation.domain.RelocationStatus;
import com.urbanmove.relocation.domain.ResourceType;
import com.urbanmove.relocation.domain.UserId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RelocationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    private static final UUID FROM = UUID.randomUUID();
    private static final UUID TO = UUID.randomUUID();
    private static final Requester OPERATOR = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.MAINTENANCE));
    private static final CreateOrderCommand COMMAND = new CreateOrderCommand(OPERATOR, FROM, TO, ResourceType.BIKE,
            3, "key");

    private final Orders orders = new Orders();
    private final Keys keys = new Keys();
    private final Set<UUID> processed = new HashSet<>();
    private final List<DomainEvent> events = new ArrayList<>();
    private final RelocationService service = new RelocationService(orders, keys,
            (id, type, at) -> processed.add(id), events::add, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void replaysTheOriginalResponseEvenAfterCompletion() {
        RelocationOrder order = service.create(COMMAND);
        UUID id = order.id();
        assertThat(service.assign(id, Optional.empty(), OPERATOR).assigneeId()).isEqualTo(OPERATOR.userId().value());
        assertThat(service.start(id, OPERATOR).startedAt()).isEqualTo(NOW);
        assertThat(service.complete(id, List.of(UUID.randomUUID()), OPERATOR).closedAt()).isEqualTo(NOW);
        assertThat(service.create(COMMAND)).isEqualTo(order);
        assertThat(service.get(id, OPERATOR).status()).isEqualTo(RelocationStatus.COMPLETED);
        assertThat(events).extracting(DomainEvent::type)
                .containsExactly("RelocationOrderCreated", "RelocationOrderCompleted", "VehicleRelocated");
        assertThat(events.get(1).payload()).containsEntry("quantity", 1);
    }

    @Test
    void checksPermissionsBeforeLookingUpAnOrderOrKey() {
        Requester user = new Requester(OPERATOR.userId(), Set.of(Role.USER));
        UUID id = service.create(COMMAND).id();
        assertThatThrownBy(() -> service.create(new CreateOrderCommand(user, FROM, TO, ResourceType.BIKE, 3, "key")))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.cancel(id, user)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.get(UUID.randomUUID(), user)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.get(UUID.randomUUID(), OPERATOR)).isInstanceOf(NotFoundException.class)
                .extracting("code").isEqualTo("RELOCATION_ORDER_NOT_FOUND");
    }

    @Test
    void translatesInvalidInputAndStateAndDoesNotPublishOnLostUpdates() {
        assertThatThrownBy(() -> service.create(new CreateOrderCommand(OPERATOR, TO, TO, ResourceType.BIKE, 1, "k")))
                .isInstanceOf(InvalidRequestException.class).extracting("code").isEqualTo("SAME_ZONE");
        UUID id = service.create(COMMAND).id();
        assertThatThrownBy(() -> service.start(id, OPERATOR)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("INVALID_STATE");
        service.assign(id, Optional.empty(), OPERATOR);
        service.start(id, OPERATOR);
        assertThatThrownBy(() -> service.complete(id, List.of(), OPERATOR)).isInstanceOf(InvalidRequestException.class)
                .extracting("code").isEqualTo("INVALID_MOVED_RESOURCES");
        orders.concurrentChange = true;
        assertThatThrownBy(() -> service.complete(id, List.of(UUID.randomUUID()), OPERATOR))
                .isInstanceOf(ConflictException.class).extracting("code").isEqualTo("INVALID_STATE");
        assertThat(events).hasSize(1);
    }

    @Test
    void theSameKeyWithOtherDataIsAConflict() {
        service.create(COMMAND);
        UUID other = UUID.randomUUID();

        for (CreateOrderCommand command : List.of(
                new CreateOrderCommand(OPERATOR, other, TO, ResourceType.BIKE, 3, "key"),
                new CreateOrderCommand(OPERATOR, FROM, other, ResourceType.BIKE, 3, "key"),
                new CreateOrderCommand(OPERATOR, FROM, TO, ResourceType.SCOOTER, 3, "key"),
                new CreateOrderCommand(OPERATOR, FROM, TO, ResourceType.BIKE, 4, "key"))) {
            assertThatThrownBy(() -> service.create(command)).isInstanceOf(ConflictException.class)
                    .extracting("code").isEqualTo("IDEMPOTENCY_KEY_CONFLICT");
        }
        assertThat(events).hasSize(1);
    }

    @Test
    void reservesTheKeyBeforeInserting() {
        keys.concurrentSave = true;
        assertThatThrownBy(() -> service.create(COMMAND)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("IDEMPOTENCY_KEY_CONFLICT");
        assertThat(orders.data).isEmpty();
        assertThat(events).isEmpty();
    }

    @Test
    void capsDemandAndDiscardsDuplicatesAndActiveOrders() {
        DemandHotspotDetected event = hotspot(ResourceType.BIKE, FROM, 72);
        assertThat(service.handle(event)).isEqualTo(Result.CREATED);
        assertThat(service.handle(event)).isEqualTo(Result.DUPLICATE);
        DemandHotspotDetected active = hotspot(ResourceType.BIKE, FROM, 2);
        assertThat(service.handle(active)).isEqualTo(Result.ALREADY_ACTIVE);
        assertThatThrownBy(() -> service.create(COMMAND)).isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("ACTIVE_ORDER_EXISTS");
        RelocationOrder order = orders.data.values().iterator().next();
        assertThat(order.origin()).isEqualTo(RelocationOrigin.DEMAND);
        assertThat(order.quantity()).isEqualTo(50);
        assertThat(events).hasSize(1);
        service.cancel(order.id(), OPERATOR);
        assertThat(service.handle(active)).isEqualTo(Result.DUPLICATE);
        assertThat(service.handle(hotspot(ResourceType.BIKE, FROM, 2))).isEqualTo(Result.CREATED);
    }

    @Test
    void consumesIncompleteAndSameZoneProposalsWithoutCreatingOrders() {
        for (DemandHotspotDetected event : List.of(hotspot(null, FROM, 1), hotspot(ResourceType.BIKE, null, 1),
                hotspot(ResourceType.BIKE, FROM, null))) {
            assertThat(service.handle(event)).isEqualTo(Result.NO_PROPOSAL);
            assertThat(service.handle(event)).isEqualTo(Result.DUPLICATE);
        }
        DemandHotspotDetected sameZone = hotspot(ResourceType.SCOOTER, TO, 2);
        assertThat(service.handle(sameZone)).isEqualTo(Result.SAME_ZONE);
        assertThat(service.handle(sameZone)).isEqualTo(Result.DUPLICATE);
        assertThat(orders.data).isEmpty();
        assertThat(events).isEmpty();
    }

    private static DemandHotspotDetected hotspot(ResourceType type, UUID from, Integer quantity) {
        return new DemandHotspotDetected(UUID.randomUUID(), TO, Optional.ofNullable(type), Optional.ofNullable(from),
                Optional.ofNullable(quantity));
    }

    private static class Keys implements IdempotencyKeys {

        private record Key(UserId user, String value) {
        }

        private final Map<Key, UUID> data = new HashMap<>();
        private boolean concurrentSave;

        @Override
        public Optional<UUID> find(UserId user, String key) {
            return Optional.ofNullable(data.get(new Key(user, key)));
        }

        @Override
        public boolean save(UserId user, String key, UUID createdId) {
            return !concurrentSave && data.putIfAbsent(new Key(user, key), createdId) == null;
        }
    }

    private static class Orders implements RelocationOrderRepository {

        private final Map<UUID, RelocationOrder> data = new HashMap<>();
        private boolean concurrentChange;

        @Override
        public boolean insertIfFree(RelocationOrder order) {
            if (data.values().stream().anyMatch(existing -> existing.closedAt() == null
                    && existing.toZoneId().equals(order.toZoneId()) && existing.resourceType() == order.resourceType())) {
                return false;
            }
            data.put(order.id(), order);
            return true;
        }

        @Override
        public Optional<RelocationOrder> findById(UUID id) {
            return Optional.ofNullable(data.get(id));
        }

        @Override
        public boolean updateIfUnchanged(RelocationOrder order, RelocationOrder read) {
            if (concurrentChange || !data.get(order.id()).equals(read)) {
                return false;
            }
            data.put(order.id(), order);
            return true;
        }

        @Override
        public PageResult<RelocationOrder> find(Optional<RelocationStatus> status, Optional<UUID> toZoneId,
                                                PageQuery page) {
            throw new UnsupportedOperationException("Pagination is covered by the HTTP tests");
        }
    }
}
