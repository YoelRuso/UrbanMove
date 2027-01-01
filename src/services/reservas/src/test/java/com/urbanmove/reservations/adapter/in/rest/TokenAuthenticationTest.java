package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.FakeIdentity;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.config.AuthConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** El servicio con su configuración por defecto, sin cabeceras de desarrollo: solo entra quien trae un token. */
@WebMvcTest(ReservationController.class)
@Import({RequesterResolver.class, AuthConfig.class})
class TokenAuthenticationTest {

    private static final FakeIdentity IDENTITY = new FakeIdentity();
    private static final String PATH = "/api/v1/reservations";
    private static final UUID USER = UUID.randomUUID();

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    ReservationUseCases useCases;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry registry) {
        registry.add("urbanmove.auth.jwks-uri", IDENTITY::jwksUri);
    }

    @AfterAll
    static void stopIdentity() {
        IDENTITY.close();
    }

    @Test
    void aTokenFromIdentityIsEnough() {
        when(useCases.list(any(), any(), any())).thenReturn(new PageResult<>(List.of(), 0, 20, 0));

        assertThat(mvc.get().uri(PATH).header("Authorization", IDENTITY.bearer(USER, "USER")).exchange())
                .hasStatusOk();
    }

    @Test
    void theDevHeadersAreIgnored() {
        var result = mvc.get().uri(PATH).header("X-User-Id", USER.toString()).header("X-Roles", "ADMIN").exchange();

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
        verifyNoInteractions(useCases);
    }

    @Test
    void theAppsCanCallFromTheBrowser() {
        var preflight = mvc.options().uri(PATH).header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key").exchange();
        assertThat(preflight).hasStatusOk().hasHeader("Access-Control-Allow-Origin", "http://localhost:5173");

        // También en los errores: si no, el navegador oculta a la app que el token ha caducado.
        var expired = mvc.get().uri(PATH).header("Origin", "http://localhost:5173").exchange();
        assertThat(expired).hasStatus(401).hasHeader("Access-Control-Allow-Origin", "http://localhost:5173");

        var other = mvc.options().uri(PATH).header("Origin", "https://example.org")
                .header("Access-Control-Request-Method", "POST").exchange();
        assertThat(other).hasStatus(403);
    }
}
