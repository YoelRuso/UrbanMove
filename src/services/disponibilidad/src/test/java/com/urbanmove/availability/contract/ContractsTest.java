package com.urbanmove.availability.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los tests de contrato solo sirven si el validador rechaza lo que no cumple. */
class ContractsTest {

    @Test
    void anAvailabilityWithAnUnknownStateDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("ResourceAvailability",
                "{\"resourceId\":\"f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f\",\"reservable\":true,"
                        + "\"state\":\"FREE\",\"zoneId\":\"11112222-3333-4444-5555-666677778888\"}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aPageWithTheOldTotalElementsFieldDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("AvailableResourcePage",
                "{\"items\":[],\"page\":0,\"size\":20,\"totalElements\":0}"))
                .isInstanceOf(AssertionError.class);
    }
}
