package com.urbanmove.rides.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los tests de contrato solo sirven si el validador rechaza lo que no cumple. */
class ContractsTest {

    @Test
    void aRideWithoutRequiredFieldsDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("Ride", "{\"id\":\"not-a-uuid\"}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aRideWithAnUnknownStatusDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("Ride",
                "{\"id\":\"9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d\",\"userId\":\"a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d\","
                        + "\"resourceId\":\"f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f\",\"status\":\"STARTED\","
                        + "\"originZoneId\":\"11112222-3333-4444-5555-666677778888\","
                        + "\"startedAt\":\"2026-12-02T09:03:30Z\"}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aPageWithTheOldTotalElementsFieldDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("RidePage",
                "{\"items\":[],\"page\":0,\"size\":20,\"totalElements\":0}"))
                .isInstanceOf(AssertionError.class);
    }
}
