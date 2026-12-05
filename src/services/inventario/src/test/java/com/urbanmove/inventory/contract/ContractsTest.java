package com.urbanmove.inventory.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los tests de contrato solo sirven si el validador rechaza lo que no cumple. */
class ContractsTest {

    @Test
    void anAssetWithAnUnknownStatusDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("Asset",
                "{\"resourceId\":\"f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f\",\"type\":\"BIKE\",\"model\":\"B-100\","
                        + "\"purchasedAt\":\"2026-12-01T10:00:00Z\",\"administrativeStatus\":\"RETIRED\"}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void anAssetWithoutPurchaseDateDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("Asset",
                "{\"resourceId\":\"f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f\",\"type\":\"BIKE\",\"model\":\"B-100\","
                        + "\"administrativeStatus\":\"ACTIVE\"}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aPageWithTheOldTotalElementsFieldDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("AssetPage",
                "{\"items\":[],\"page\":0,\"size\":20,\"totalElements\":0}"))
                .isInstanceOf(AssertionError.class);
    }
}
