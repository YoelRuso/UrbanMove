package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.application.AvailabilityUnreachableException;
import com.urbanmove.reservations.application.IdempotencyKeyConflictException;
import com.urbanmove.reservations.application.ReservationAccessDeniedException;
import com.urbanmove.reservations.application.ReservationNotFoundException;
import com.urbanmove.reservations.application.ResourceUnavailableException;
import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.contract.Contracts;
import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.config.AuthConfig;
import com.urbanmove.reservations.domain.InvalidTransitionException;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Prueba el adaptador REST: rutas, códigos, cuerpo y traducción de errores. La aplicación es un mock. */
@WebMvcTest(ReservationController.class)
@Import({RequesterResolver.class, AuthConfig.class})
@TestPropertySource(properties = "urbanmove.auth.dev-headers=true")
class ReservationControllerTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID RESOURCE = UUID.randomUUID();

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    ReservationUseCases useCases;

    private final Reservation reservation = Reservation.create(new UserId(USER), new ResourceId(RESOURCE),
            new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888")), Instant.parse("2026-12-01T10:00:00Z"), Duration.ofMinutes(15));

    @Test
    void createReturns201WithLocationAndTakesTheUserFromTheRequester() throws Exception {
        when(useCases.create(any())).thenReturn(reservation);

        var result = mvc.post().uri("/api/v1/reservations")
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .header("Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resourceId\":\"" + RESOURCE + "\",\"userId\":\"" + UUID.randomUUID() + "\"}")
                .exchange();

        assertThat(result).hasStatus(201)
                .hasHeader("Location", "http://localhost/api/v1/reservations/" + reservation.id().value());
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("CREATED");
        assertThat(result).bodyJson().extractingPath("$.zoneId").isEqualTo("11112222-3333-4444-5555-666677778888");
        assertThat(result).bodyJson().extractingPath("$.expiresAt").isEqualTo("2026-12-01T10:15:00Z");

        ArgumentCaptor<CreateReservationCommand> command = ArgumentCaptor.forClass(CreateReservationCommand.class);
        verify(useCases).create(command.capture());
        assertThat(command.getValue().requester().userId()).isEqualTo(new UserId(USER));
        assertThat(command.getValue().resourceId()).isEqualTo(new ResourceId(RESOURCE));
        assertThat(command.getValue().idempotencyKey()).isEqualTo("key-1");
        Contracts.assertMatchesApiSchema("Reservation", result.getResponse().getContentAsString());
    }

    @Test
    void createWithoutIdempotencyKeyIsA400Problem() {
        var result = mvc.post().uri("/api/v1/reservations")
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .contentType(MediaType.APPLICATION_JSON).content("{\"resourceId\":\"" + RESOURCE + "\"}")
                .exchange();

        assertProblem(result, 400, "BAD_REQUEST");
        verifyNoInteractions(useCases);
    }

    @Test
    void createWithATooLongIdempotencyKeyIsA400Problem() {
        var result = asUser(mvc.post().uri("/api/v1/reservations"))
                .header("Idempotency-Key", "x".repeat(201))
                .contentType(MediaType.APPLICATION_JSON).content("{\"resourceId\":\"" + RESOURCE + "\"}")
                .exchange();

        assertProblem(result, 400, "INVALID_IDEMPOTENCY_KEY");
        verifyNoInteractions(useCases);
    }

    @Test
    void reusedIdempotencyKeyIsA409Problem() {
        when(useCases.create(any())).thenThrow(new IdempotencyKeyConflictException("other resource"));

        var result = asCreator(mvc.post().uri("/api/v1/reservations"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"resourceId\":\"" + RESOURCE + "\"}")
                .exchange();

        assertProblem(result, 409, "IDEMPOTENCY_KEY_CONFLICT");
    }

    @Test
    void keepsTheCorrelationIdAndReturnsItInHeaderAndProblem() {
        UUID correlationId = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(useCases.get(eq(new ReservationId(id)), any()))
                .thenThrow(new ReservationNotFoundException(new ReservationId(id)));

        var result = asUser(mvc.get().uri("/api/v1/reservations/" + id))
                .header("X-Correlation-Id", correlationId.toString()).exchange();

        assertThat(result).hasHeader("X-Correlation-Id", correlationId.toString());
        assertThat(result).bodyJson().extractingPath("$.correlationId").isEqualTo(correlationId.toString());
    }

    @Test
    void generatesACorrelationIdWhenMissingOrInvalid() {
        when(useCases.get(any(), any())).thenReturn(reservation);

        var missing = asUser(mvc.get().uri("/api/v1/reservations/" + reservation.id().value())).exchange();
        var invalid = asUser(mvc.get().uri("/api/v1/reservations/" + reservation.id().value()))
                .header("X-Correlation-Id", "not-a-uuid").exchange();

        assertThat(UUID.fromString(missing.getResponse().getHeader("X-Correlation-Id"))).isNotNull();
        assertThat(UUID.fromString(invalid.getResponse().getHeader("X-Correlation-Id"))).isNotNull();
    }

    @Test
    void createWithoutResourceIdIsA400Problem() {
        var result = asCreator(mvc.post().uri("/api/v1/reservations"))
                .contentType(MediaType.APPLICATION_JSON).content("{}").exchange();

        assertThat(result).hasStatus(400).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        verifyNoInteractions(useCases);
    }

    @Test
    void requestsWithoutIdentityAre401() {
        var result = mvc.get().uri("/api/v1/reservations/" + UUID.randomUUID()).exchange();

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void requestsWithAnUnknownRoleAre401() {
        var result = mvc.get().uri("/api/v1/reservations/" + UUID.randomUUID())
                .header("X-User-Id", USER.toString()).header("X-Roles", "ROOT").exchange();

        assertThat(result).hasStatus(401);
    }

    @Test
    void translatesApplicationErrorsToProblemCodes() {
        UUID id = UUID.randomUUID();
        when(useCases.get(eq(new ReservationId(id)), any()))
                .thenThrow(new ReservationNotFoundException(new ReservationId(id)));
        when(useCases.confirm(eq(new ReservationId(id)), any()))
                .thenThrow(new InvalidTransitionException(new ReservationId(id), ReservationStatus.EXPIRED,
                        ReservationStatus.CONFIRMED));
        when(useCases.cancel(eq(new ReservationId(id)), any()))
                .thenThrow(new ReservationAccessDeniedException("not yours"));

        assertProblem(asUser(mvc.get().uri("/api/v1/reservations/" + id)).exchange(), 404, "RESERVATION_NOT_FOUND");
        assertProblem(asUser(mvc.post().uri("/api/v1/reservations/" + id + "/confirm")).exchange(), 409, "INVALID_STATE");
        assertProblem(asUser(mvc.post().uri("/api/v1/reservations/" + id + "/cancel")).exchange(), 403, "FORBIDDEN");
    }

    @Test
    void createTranslatesUnavailableAndUnreachable() {
        when(useCases.create(any()))
                .thenThrow(new ResourceUnavailableException(new ResourceId(RESOURCE)))
                .thenThrow(new AvailabilityUnreachableException("timeout"));
        String body = "{\"resourceId\":\"" + RESOURCE + "\"}";

        assertProblem(asCreator(mvc.post().uri("/api/v1/reservations"))
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange(), 409, "RESOURCE_UNAVAILABLE");
        assertProblem(asCreator(mvc.post().uri("/api/v1/reservations"))
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange(), 503, "AVAILABILITY_UNREACHABLE");
    }

    @Test
    void listPassesFilterAndPageAndReturnsAPage() throws Exception {
        when(useCases.list(eq(Optional.of(ReservationStatus.CREATED)), eq(new PageQuery(1, 5)), any()))
                .thenReturn(new PageResult<>(List.of(reservation), 1, 5, 6));

        var result = asUser(mvc.get().uri("/api/v1/reservations?status=CREATED&page=1&size=5")).exchange();

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(6);
        assertThat(result).bodyJson().extractingPath("$.items[0].id").isEqualTo(reservation.id().value().toString());
        Contracts.assertMatchesApiSchema("ReservationPage", result.getResponse().getContentAsString());
    }

    @Test
    void listRejectsTooLargePages() {
        var result = asUser(mvc.get().uri("/api/v1/reservations?size=1000")).exchange();

        assertThat(result).hasStatus(400);
        verifyNoInteractions(useCases);
    }

    @Test
    void expireReturnsTheNumberOfExpiredReservations() throws Exception {
        when(useCases.expireDue(any(Requester.class))).thenReturn(3);

        var result = mvc.post().uri("/internal/v1/reservations/expire")
                .header("X-User-Id", UUID.randomUUID().toString()).header("X-Roles", "SYSTEM").exchange();

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.expired").isEqualTo(3);
        Contracts.assertMatchesApiPointer(
                "/paths/~1internal~1v1~1reservations~1expire/post/responses/200/content/application~1json/schema",
                result.getResponse().getContentAsString());
        ArgumentCaptor<Requester> requester = ArgumentCaptor.forClass(Requester.class);
        verify(useCases).expireDue(requester.capture());
        assertThat(requester.getValue().roles()).isEqualTo(Set.of(Role.SYSTEM));
    }

    private MockMvcTester.MockMvcRequestBuilder asUser(MockMvcTester.MockMvcRequestBuilder request) {
        return request.header("X-User-Id", USER.toString()).header("X-Roles", "USER");
    }

    private MockMvcTester.MockMvcRequestBuilder asCreator(MockMvcTester.MockMvcRequestBuilder request) {
        return asUser(request).header("Idempotency-Key", UUID.randomUUID().toString());
    }

    private static void assertProblem(org.springframework.test.web.servlet.assertj.MvcTestResult result,
                                      int status, String code) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
        assertThat(result).bodyJson().extractingPath("$.correlationId").isNotNull();
        try {
            Contracts.assertMatchesApiSchema("Problem", result.getResponse().getContentAsString());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
