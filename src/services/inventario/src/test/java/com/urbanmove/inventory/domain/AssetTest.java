package com.urbanmove.inventory.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssetTest {

    private static final Instant PURCHASED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ResourceId ID = new ResourceId(UUID.randomUUID());

    @Test
    void aPurchasedAssetIsActiveWithItsPurchaseData() {
        Asset asset = Asset.purchased(ID, ResourceType.SCOOTER, "S-200", PURCHASED, NOW);

        assertThat(asset.administrativeStatus()).isEqualTo(AdministrativeStatus.ACTIVE);
        assertThat(asset.type()).isEqualTo(ResourceType.SCOOTER);
        assertThat(asset.model()).isEqualTo("S-200");
        assertThat(asset.purchasedAt()).isEqualTo(PURCHASED);
        assertThat(asset.registeredAt()).isEqualTo(NOW);
    }

    @Test
    void rejectsMissingOrBlankData() {
        assertThatThrownBy(() -> Asset.purchased(ID, ResourceType.BIKE, " ", PURCHASED, NOW))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("model");
        assertThatThrownBy(() -> Asset.purchased(ID, null, "B-100", PURCHASED, NOW))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("type");
        assertThatThrownBy(() -> Asset.purchased(ID, ResourceType.BIKE, "B-100", null, NOW))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("purchasedAt");
    }
}
