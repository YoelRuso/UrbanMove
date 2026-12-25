package com.urbanmove.reservations.contract;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los tests de contrato solo sirven si el validador rechaza lo que no cumple. */
class ContractsTest {

    @Test
    void aReservationWithoutRequiredFieldsDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("Reservation", "{\"id\":\"not-a-uuid\"}"))
                .isInstanceOf(AssertionError.class);
    }

    @Test
    void aPageWithTheOldTotalElementsFieldDoesNotMatchTheApi() {
        assertThatThrownBy(() -> Contracts.assertMatchesApiSchema("ReservationPage",
                "{\"items\":[],\"page\":0,\"size\":20,\"totalElements\":0}"))
                .isInstanceOf(AssertionError.class);
    }
}
