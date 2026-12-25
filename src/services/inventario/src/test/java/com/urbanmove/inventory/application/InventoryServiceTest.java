package com.urbanmove.inventory.application;

import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.application.port.in.Requester;
import com.urbanmove.inventory.application.port.in.Role;
import com.urbanmove.inventory.application.port.in.VehiclePurchased;
import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final Instant PURCHASED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Requester MAINTENANCE = new Requester(UUID.randomUUID(), Set.of(Role.MAINTENANCE));
    private static final Requester ADMIN = new Requester(UUID.randomUUID(), Set.of(Role.ADMIN));
    private static final Requester USER = new Requester(UUID.randomUUID(), Set.of(Role.USER));
    private static final Requester SYSTEM = new Requester(UUID.randomUUID(), Set.of(Role.SYSTEM));

    private final InMemoryAssets store = new InMemoryAssets();
    private final InventoryService service = new InventoryService(store, store, Clock.fixed(NOW, ZoneOffset.UTC));
    private final ResourceId bike = new ResourceId(UUID.randomUUID());

    private static VehiclePurchased purchased(ResourceId id, ResourceType type, Instant purchasedAt) {
        return new VehiclePurchased(UUID.randomUUID(), id, type, "M-1", purchasedAt);
    }

    @Test
    void aPurchaseRegistersAnActiveAsset() {
        assertThat(service.handle(purchased(bike, ResourceType.BIKE, PURCHASED))).isTrue();

        Asset asset = service.get(bike, MAINTENANCE);
        assertThat(asset.type()).isEqualTo(ResourceType.BIKE);
        assertThat(asset.purchasedAt()).isEqualTo(PURCHASED);
        assertThat(asset.administrativeStatus()).isEqualTo(AdministrativeStatus.ACTIVE);
        assertThat(asset.registeredAt()).isEqualTo(NOW);
    }

    @Test
    void aRepeatedEventIsDiscardedWithoutError() {
        VehiclePurchased event = purchased(bike, ResourceType.BIKE, PURCHASED);

        assertThat(service.handle(event)).isTrue();
        assertThat(service.handle(event)).isFalse();
        assertThat(service.list(AssetFilter.none(), new PageQuery(0, 20), ADMIN).total()).isEqualTo(1);
    }

    @Test
    void aSecondPurchaseOfTheSameResourceWithAnotherEventIdIsRejected() {
        service.handle(purchased(bike, ResourceType.BIKE, PURCHASED));

        assertThatThrownBy(() -> service.handle(purchased(bike, ResourceType.SCOOTER, PURCHASED)))
                .isInstanceOf(DuplicateAssetException.class).hasMessageContaining(bike.value().toString());
        assertThat(service.get(bike, ADMIN).type()).as("el primero no cambia").isEqualTo(ResourceType.BIKE);
    }

    @Test
    void listsWithOptionalFiltersNewestPurchasesFirst() {
        ResourceId older = new ResourceId(UUID.randomUUID());
        ResourceId scooter = new ResourceId(UUID.randomUUID());
        service.handle(purchased(older, ResourceType.BIKE, PURCHASED.minusSeconds(86_400)));
        service.handle(purchased(bike, ResourceType.BIKE, PURCHASED));
        service.handle(purchased(scooter, ResourceType.SCOOTER, PURCHASED));

        PageResult<Asset> bikes = service.list(new AssetFilter(Optional.of(ResourceType.BIKE), Optional.empty()),
                new PageQuery(0, 20), MAINTENANCE);
        assertThat(bikes.items()).extracting(Asset::id).containsExactly(bike, older);
        assertThat(bikes.total()).isEqualTo(2);

        PageResult<Asset> secondPage = service.list(
                new AssetFilter(Optional.empty(), Optional.of(AdministrativeStatus.ACTIVE)), new PageQuery(1, 2), ADMIN);
        assertThat(secondPage.items()).extracting(Asset::id).containsExactly(older);
        assertThat(secondPage.total()).isEqualTo(3);
    }

    @Test
    void onlyMaintenanceAndAdminCanReadAssets() {
        service.handle(purchased(bike, ResourceType.BIKE, PURCHASED));

        assertThatThrownBy(() -> service.get(bike, USER)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.get(bike, SYSTEM)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.list(AssetFilter.none(), new PageQuery(0, 20), USER))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void anUnknownAssetIsNotFound() {
        assertThatThrownBy(() -> service.get(bike, ADMIN)).isInstanceOf(AssetNotFoundException.class);
    }
}
