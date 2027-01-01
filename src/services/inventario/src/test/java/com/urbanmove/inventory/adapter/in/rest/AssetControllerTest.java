package com.urbanmove.inventory.adapter.in.rest;

import com.urbanmove.inventory.application.AccessDeniedException;
import com.urbanmove.inventory.application.AssetNotFoundException;
import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.AssetQueries;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.config.AuthConfig;
import com.urbanmove.inventory.contract.Contracts;
import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Prueba el adaptador REST: rutas, códigos, cuerpo según el OpenAPI y traducción de errores. */
@WebMvcTest(AssetController.class)
@Import({RequesterResolver.class, AuthConfig.class})
@TestPropertySource(properties = "urbanmove.auth.dev-headers=true")
class AssetControllerTest {

    private static final String USER = UUID.randomUUID().toString();

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    AssetQueries queries;

    private final Asset scooter = Asset.purchased(new ResourceId(UUID.randomUUID()), ResourceType.SCOOTER, "S-200",
            Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-05T10:00:00.123456Z"));

    @Test
    void listReturnsAPageThatMatchesTheContractAndPassesTheFilters() throws Exception {
        when(queries.list(any(), any(), any())).thenReturn(new PageResult<>(List.of(scooter), 1, 5, 6));

        var result = mvc.get().uri("/api/v1/assets?type=SCOOTER&status=ACTIVE&page=1&size=5")
                .header("X-User-Id", USER).header("X-Roles", "MAINTENANCE").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.items[0].resourceId")
                .isEqualTo(scooter.id().value().toString());
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(6);
        Contracts.assertMatchesApiSchema("AssetPage", result.getResponse().getContentAsString());

        ArgumentCaptor<AssetFilter> filter = ArgumentCaptor.forClass(AssetFilter.class);
        verify(queries).list(filter.capture(), eq(new PageQuery(1, 5)), any());
        assertThat(filter.getValue()).isEqualTo(
                new AssetFilter(Optional.of(ResourceType.SCOOTER), Optional.of(AdministrativeStatus.ACTIVE)));
    }

    @Test
    void getReturnsTheAssetThatMatchesTheContractWithoutInternalFields() throws Exception {
        when(queries.get(eq(scooter.id()), any())).thenReturn(scooter);

        var result = mvc.get().uri("/api/v1/assets/{id}", scooter.id().value())
                .header("X-User-Id", USER).header("X-Roles", "ADMIN").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.model").isEqualTo("S-200");
        assertThat(result).bodyJson().extractingPath("$.purchasedAt").isEqualTo("2026-12-01T10:00:00Z");
        assertThat(result).bodyJson().extractingPath("$.administrativeStatus").isEqualTo("ACTIVE");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("registeredAt");
        Contracts.assertMatchesApiSchema("Asset", result.getResponse().getContentAsString());
    }

    @Test
    void translatesErrorsToProblemDetailsWithCodeAndCorrelationId() {
        UUID correlation = UUID.randomUUID();
        when(queries.get(any(), any())).thenThrow(new AssetNotFoundException(scooter.id()));

        var result = mvc.get().uri("/api/v1/assets/{id}", scooter.id().value())
                .header("X-User-Id", USER).header("X-Roles", "ADMIN")
                .header("X-Correlation-Id", correlation.toString()).exchange();

        assertThat(result).hasStatus(404).hasHeader("X-Correlation-Id", correlation.toString());
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("ASSET_NOT_FOUND");
        assertThat(result).bodyJson().extractingPath("$.correlationId").isEqualTo(correlation.toString());
    }

    @Test
    void forbiddenWhenTheApplicationDeniesIt() {
        when(queries.list(any(), any(), any())).thenThrow(new AccessDeniedException("no"));

        var result = mvc.get().uri("/api/v1/assets")
                .header("X-User-Id", USER).header("X-Roles", "USER").exchange();

        assertThat(result).hasStatus(403);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void unauthorizedWithoutIdentity() {
        var result = mvc.get().uri("/api/v1/assets").exchange();

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
        verifyNoInteractions(queries);
    }

    @Test
    void badRequestForInvalidParameters() {
        assertThat(mvc.get().uri("/api/v1/assets?size=101")
                .header("X-User-Id", USER).header("X-Roles", "ADMIN").exchange()).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/assets?type=CAR")
                .header("X-User-Id", USER).header("X-Roles", "ADMIN").exchange()).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/assets?status=RETIRED")
                .header("X-User-Id", USER).header("X-Roles", "ADMIN").exchange()).hasStatus(400);
        var badId = mvc.get().uri("/api/v1/assets/not-a-uuid")
                .header("X-User-Id", USER).header("X-Roles", "ADMIN").exchange();
        assertThat(badId).hasStatus(400);
        assertThat(badId).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
        verifyNoInteractions(queries);
    }
}
