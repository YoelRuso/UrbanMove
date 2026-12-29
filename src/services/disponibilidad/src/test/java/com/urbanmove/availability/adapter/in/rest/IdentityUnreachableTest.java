package com.urbanmove.availability.adapter.in.rest;

import com.urbanmove.availability.FakeIdentity;
import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.config.AuthConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/** Si nunca se ha podido leer la clave pública, el servicio responde 503: no puede saber si el token es bueno. */
@WebMvcTest(AvailabilityController.class)
@Import({RequesterResolver.class, AuthConfig.class})
class IdentityUnreachableTest {

    private static final FakeIdentity IDENTITY = new FakeIdentity();
    private static final String PATH = "/api/v1/availability";
    private static final UUID USER = UUID.randomUUID();

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    AvailabilityQueries useCases;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry registry) {
        registry.add("urbanmove.auth.jwks-uri", IDENTITY::jwksUri);
    }

    @AfterAll
    static void stopIdentity() {
        IDENTITY.close();
    }

    @Test
    void answers503WhenTheKeyWasNeverRead() {
        IDENTITY.goDown();

        var result = mvc.get().uri(PATH).header("Authorization", IDENTITY.bearer(USER, "USER")).exchange();

        assertThat(result).hasStatus(503);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("IDENTITY_UNREACHABLE");
        assertThat(result).bodyJson().extractingPath("$.correlationId").isNotNull();
        verifyNoInteractions(useCases);
    }
}
