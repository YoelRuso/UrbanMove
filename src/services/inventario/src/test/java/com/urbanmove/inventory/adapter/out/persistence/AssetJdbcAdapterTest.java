package com.urbanmove.inventory.adapter.out.persistence;

import com.urbanmove.inventory.TestcontainersConfiguration;
import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.application.port.out.AssetRepository;
import com.urbanmove.inventory.application.port.out.ProcessedEvents;
import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba los adaptadores JDBC contra PostgreSQL real (Testcontainers) con el esquema de Flyway. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AssetJdbcAdapterTest {

    @Autowired
    AssetRepository repository;

    @Autowired
    ProcessedEvents processedEvents;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    private Asset stored(ResourceType type, String model, Instant purchasedAt) {
        Asset asset = Asset.purchased(new ResourceId(UUID.randomUUID()), type, model, purchasedAt, now);
        assertThat(repository.insert(asset)).isTrue();
        return asset;
    }

    @Test
    void savesAndLoadsAnAssetAndRejectsTheSameIdTwice() {
        Asset asset = stored(ResourceType.SCOOTER, "S-200", Instant.parse("2026-12-01T10:00:00Z"));

        assertThat(repository.findById(asset.id())).contains(asset);
        assertThat(repository.insert(Asset.purchased(asset.id(), ResourceType.BIKE, "B-1", now, now)))
                .as("same id twice").isFalse();
        assertThat(repository.findById(asset.id()).orElseThrow().type()).isEqualTo(ResourceType.SCOOTER);
        assertThat(repository.findById(new ResourceId(UUID.randomUUID()))).isEmpty();
    }

    @Test
    void listsWithFiltersNewestPurchasesFirstAndPages() {
        // Fechas de compra en el futuro lejano para quedar las primeras aunque otros tests hayan guardado activos.
        String model = "model-" + UUID.randomUUID();
        Instant base = Instant.parse("2999-01-01T00:00:00Z");
        Asset oldest = stored(ResourceType.BIKE, model, base);
        Asset newest = stored(ResourceType.BIKE, model, base.plusSeconds(120));
        Asset middle = stored(ResourceType.BIKE, model, base.plusSeconds(60));
        stored(ResourceType.SCOOTER, model, base.plusSeconds(180));

        AssetFilter bikes = new AssetFilter(Optional.of(ResourceType.BIKE), Optional.of(AdministrativeStatus.ACTIVE));
        PageResult<Asset> page0 = repository.find(bikes, new PageQuery(0, 2));
        PageResult<Asset> page1 = repository.find(bikes, new PageQuery(1, 2));

        assertThat(page0.items()).extracting(Asset::id).containsExactly(newest.id(), middle.id());
        assertThat(page1.items().getFirst().id()).isEqualTo(oldest.id());
        assertThat(page0.total()).isGreaterThanOrEqualTo(3);
        assertThat(repository.find(AssetFilter.none(), new PageQuery(0, 1)).items().getFirst().type())
                .as("sin filtro, el más reciente es el patinete").isEqualTo(ResourceType.SCOOTER);
    }

    @Test
    void marksAnEventAsProcessedOnlyOnce() {
        UUID eventId = UUID.randomUUID();

        assertThat(processedEvents.markProcessed(eventId, "VehiclePurchased", now)).isTrue();
        assertThat(processedEvents.markProcessed(eventId, "VehiclePurchased", now)).isFalse();
    }
}
