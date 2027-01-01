package com.urbanmove.availability.adapter.in.rest;

import com.urbanmove.availability.application.AccessDeniedException;
import com.urbanmove.availability.application.ResourceNotFoundException;
import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.config.AuthConfig;
import com.urbanmove.availability.contract.Contracts;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;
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
@WebMvcTest(AvailabilityController.class)
@Import({RequesterResolver.class, AuthConfig.class})
@TestPropertySource(properties = "urbanmove.auth.dev-headers=true")
class AvailabilityControllerTest {

    private static final String USER = UUID.randomUUID().toString();
    private static final UUID ZONE = UUID.fromString("11112222-3333-4444-5555-666677778888");

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    AvailabilityQueries queries;

    private final Resource bike = Resource.purchased(new ResourceId(UUID.randomUUID()), ResourceType.BIKE,
            new ZoneId(ZONE), Instant.parse("2026-12-05T10:00:00Z"));

    @Test
    void listReturnsAPageThatMatchesTheContractAndPassesTheFilters() throws Exception {
        when(queries.listReservable(any(), any(), any())).thenReturn(new PageResult<>(List.of(bike), 1, 5, 6));

        var result = mvc.get().uri("/api/v1/availability?zoneId={zone}&type=BIKE&page=1&size=5", ZONE)
                .header("X-User-Id", USER).header("X-Roles", "USER").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.items[0].resourceId").isEqualTo(bike.id().value().toString());
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(6);
        Contracts.assertMatchesApiSchema("AvailableResourcePage", result.getResponse().getContentAsString());

        ArgumentCaptor<ReservableFilter> filter = ArgumentCaptor.forClass(ReservableFilter.class);
        verify(queries).listReservable(filter.capture(), eq(new PageQuery(1, 5)), any());
        assertThat(filter.getValue()).isEqualTo(
                new ReservableFilter(Optional.of(new ZoneId(ZONE)), Optional.of(ResourceType.BIKE)));
    }

    @Test
    void getReturnsTheStateThatMatchesTheContract() throws Exception {
        bike.reserve(Instant.parse("2026-12-05T10:01:00Z"));
        when(queries.get(eq(bike.id()), any())).thenReturn(bike);

        var result = mvc.get().uri("/api/v1/availability/{id}", bike.id().value())
                .header("X-User-Id", USER).header("X-Roles", "SYSTEM").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.state").isEqualTo("RESERVED");
        assertThat(result).bodyJson().extractingPath("$.reservable").isEqualTo(false);
        Contracts.assertMatchesApiSchema("ResourceAvailability", result.getResponse().getContentAsString());
    }

    @Test
    void translatesErrorsToProblemDetailsWithCodeAndCorrelationId() {
        UUID correlation = UUID.randomUUID();
        when(queries.get(any(), any())).thenThrow(new ResourceNotFoundException(bike.id()));

        var result = mvc.get().uri("/api/v1/availability/{id}", bike.id().value())
                .header("X-User-Id", USER).header("X-Roles", "USER")
                .header("X-Correlation-Id", correlation.toString()).exchange();

        assertThat(result).hasStatus(404).hasHeader("X-Correlation-Id", correlation.toString());
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(result).bodyJson().extractingPath("$.correlationId").isEqualTo(correlation.toString());
    }

    @Test
    void forbiddenWhenTheApplicationDeniesIt() {
        when(queries.listReservable(any(), any(), any())).thenThrow(new AccessDeniedException("no"));

        var result = mvc.get().uri("/api/v1/availability")
                .header("X-User-Id", USER).header("X-Roles", "MAINTENANCE").exchange();

        assertThat(result).hasStatus(403);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void unauthorizedWithoutIdentity() {
        var result = mvc.get().uri("/api/v1/availability").exchange();

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
        verifyNoInteractions(queries);
    }

    @Test
    void badRequestForInvalidParameters() {
        assertThat(mvc.get().uri("/api/v1/availability?size=101")
                .header("X-User-Id", USER).header("X-Roles", "USER").exchange()).hasStatus(400);
        assertThat(mvc.get().uri("/api/v1/availability?type=CAR")
                .header("X-User-Id", USER).header("X-Roles", "USER").exchange()).hasStatus(400);
        var badId = mvc.get().uri("/api/v1/availability/not-a-uuid")
                .header("X-User-Id", USER).header("X-Roles", "USER").exchange();
        assertThat(badId).hasStatus(400);
        assertThat(badId).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
        verifyNoInteractions(queries);
    }
}
