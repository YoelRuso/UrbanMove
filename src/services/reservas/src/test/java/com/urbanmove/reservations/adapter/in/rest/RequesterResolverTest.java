package com.urbanmove.reservations.adapter.in.rest;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Por defecto el servicio no se fía de las cabeceras: sin autenticación decidida, todo es 401. */
class RequesterResolverTest {

    @Test
    void rejectsEverythingUnlessDevHeadersAreEnabled() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-User-Id", "8d0e5b0e-1111-4d6b-9d55-7b8a3c5d9e01");
        request.addHeader("X-User-Roles", "ADMIN");

        assertThatThrownBy(() -> new RequesterResolver(false).resolve(request))
                .isInstanceOf(UnauthenticatedException.class);
    }
}
