package com.urbanmove.rides.adapter.in.rest;

import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.application.ReservationNotActiveException;
import com.urbanmove.rides.application.ReservationResourceMismatchException;
import com.urbanmove.rides.application.ResourceUnavailableException;
import com.urbanmove.rides.application.RideAccessDeniedException;
import com.urbanmove.rides.application.RideConflictException;
import com.urbanmove.rides.application.RideNotFoundException;
import com.urbanmove.rides.application.ZoneNotAllowedException;
import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.application.port.in.Requester;
import com.urbanmove.rides.application.port.in.RideUseCases;
import com.urbanmove.rides.application.port.in.Role;
import com.urbanmove.rides.application.port.in.StartRideCommand;
import com.urbanmove.rides.config.AuthConfig;
import com.urbanmove.rides.contract.Contracts;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.Tariff;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.math.BigDecimal;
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
@WebMvcTest(RideController.class)
@Import({RequesterResolver.class, AuthConfig.class})
@TestPropertySource(properties = "urbanmove.auth.dev-headers=true")
class RideControllerTest {

    private static final UUID USER = UUID.fromString("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
    private static final UUID RESOURCE = UUID.fromString("f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f");
    private static final UUID RESERVATION = UUID.fromString("3d9c1a52-8f0e-4b7a-9c64-2e5f7a8b9c10");
    private static final UUID ORIGIN = UUID.fromString("11112222-3333-4444-5555-666677778888");
    private static final UUID DESTINATION = UUID.fromString("22223333-4444-4555-8666-777788889999");
    private static final Instant START = Instant.parse("2026-12-02T09:03:30Z");

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    RideUseCases useCases;

    private Ride inProgress() {
        return Ride.start(new UserId(USER), new ResourceId(RESOURCE), Optional.of(new ReservationId(RESERVATION)),
                new ZoneId(ORIGIN), START);
    }

    private Ride finished() {
        Ride ride = inProgress();
        ride.finish(new ZoneId(DESTINATION), START.plusSeconds(720), new Tariff(new Money(new BigDecimal("0.20"), "EUR")));
        return ride;
    }

    private MvcTestResult startRide(String body) {
        return mvc.post().uri("/api/v1/rides")
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .header("Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON).content(body)
                .exchange();
    }

    private MvcTestResult finishRide(UUID id) {
        return mvc.post().uri("/api/v1/rides/{id}/finish", id)
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"destinationZoneId\":\"" + DESTINATION + "\"}")
                .exchange();
    }

    @Test
    void startReturns201WithLocationAndABodyThatFollowsTheContract() throws Exception {
        Ride ride = inProgress();
        when(useCases.start(any())).thenReturn(ride);

        var result = startRide("{\"resourceId\":\"" + RESOURCE + "\",\"reservationId\":\"" + RESERVATION + "\"}");

        assertThat(result).hasStatus(201)
                .hasHeader("Location", "http://localhost/api/v1/rides/" + ride.id().value());
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("IN_PROGRESS");
        assertThat(result).bodyJson().extractingPath("$.originZoneId").isEqualTo(ORIGIN.toString());
        Contracts.assertMatchesApiSchema("Ride", result.getResponse().getContentAsString());
    }

    @Test
    void startTakesTheUserFromTheRequesterAndPassesTheReservation() {
        when(useCases.start(any())).thenReturn(inProgress());

        startRide("{\"resourceId\":\"" + RESOURCE + "\",\"reservationId\":\"" + RESERVATION + "\",\"userId\":\""
                + UUID.randomUUID() + "\"}");

        ArgumentCaptor<StartRideCommand> command = ArgumentCaptor.forClass(StartRideCommand.class);
        verify(useCases).start(command.capture());
        assertThat(command.getValue().requester()).isEqualTo(new Requester(new UserId(USER), Set.of(Role.USER)));
        assertThat(command.getValue().resourceId()).isEqualTo(new ResourceId(RESOURCE));
        assertThat(command.getValue().reservationId()).contains(new ReservationId(RESERVATION));
        assertThat(command.getValue().idempotencyKey()).isEqualTo("key-1");
    }

    @Test
    void startWithoutReservationIsAllowed() {
        when(useCases.start(any())).thenReturn(inProgress());

        assertThat(startRide("{\"resourceId\":\"" + RESOURCE + "\"}")).hasStatus(201);

        ArgumentCaptor<StartRideCommand> command = ArgumentCaptor.forClass(StartRideCommand.class);
        verify(useCases).start(command.capture());
        assertThat(command.getValue().reservationId()).isEmpty();
    }

    @Test
    void startWithoutIdempotencyKeyIs400() {
        var result = mvc.post().uri("/api/v1/rides")
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .contentType(MediaType.APPLICATION_JSON).content("{\"resourceId\":\"" + RESOURCE + "\"}")
                .exchange();

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
        verifyNoInteractions(useCases);
    }

    @Test
    void startWithoutResourceIs400() {
        assertThat(startRide("{}")).hasStatus(400);
        verifyNoInteractions(useCases);
    }

    @Test
    void withoutIdentityIs401() {
        var result = mvc.get().uri("/api/v1/rides/{id}", UUID.randomUUID()).exchange();

        assertThat(result).hasStatus(401);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void startErrorsFollowTheContract() {
        when(useCases.start(any())).thenThrow(new ReservationNotActiveException("used"));
        assertCode(startRide("{\"resourceId\":\"" + RESOURCE + "\"}"), 409, "RESERVATION_NOT_ACTIVE");
    }

    @Test
    void unavailableResourceIs409() {
        when(useCases.start(any())).thenThrow(new ResourceUnavailableException("busy"));
        assertCode(startRide("{\"resourceId\":\"" + RESOURCE + "\"}"), 409, "RESOURCE_UNAVAILABLE");
    }

    @Test
    void reservationForAnotherResourceIs400() {
        when(useCases.start(any())).thenThrow(new ReservationResourceMismatchException("other"));
        assertCode(startRide("{\"resourceId\":\"" + RESOURCE + "\"}"), 400, "RESERVATION_RESOURCE_MISMATCH");
    }

    @Test
    void reservationsDownIs503() {
        when(useCases.start(any())).thenThrow(
                new DependencyUnreachableException(Dependency.RESERVATIONS, "down"));
        assertCode(startRide("{\"resourceId\":\"" + RESOURCE + "\"}"), 503, "RESERVATIONS_UNREACHABLE");
    }

    @Test
    void finishReturnsTheFinishedRideWithItsCost() throws Exception {
        Ride ride = finished();
        when(useCases.finish(eq(ride.id()), eq(new ZoneId(DESTINATION)), any())).thenReturn(ride);

        var result = finishRide(ride.id().value());

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("FINISHED");
        assertThat(result).bodyJson().extractingPath("$.durationSeconds").isEqualTo(720);
        assertThat(result).bodyJson().extractingPath("$.preliminaryCost.amount").isEqualTo(2.40);
        assertThat(result).bodyJson().extractingPath("$.preliminaryCost.currency").isEqualTo("EUR");
        Contracts.assertMatchesApiSchema("Ride", result.getResponse().getContentAsString());
    }

    @Test
    void finishErrorsFollowTheContract() {
        UUID id = UUID.randomUUID();
        when(useCases.finish(eq(new RideId(id)), any(), any())).thenThrow(new ZoneNotAllowedException("no"));
        assertCode(finishRide(id), 400, "ZONE_NOT_ALLOWED");
    }

    @Test
    void finishingAFinishedRideIs409() {
        UUID id = UUID.randomUUID();
        when(useCases.finish(eq(new RideId(id)), any(), any())).thenThrow(new RideConflictException("finished"));
        assertCode(finishRide(id), 409, "INVALID_STATE");
    }

    @Test
    void zonesDownIs503() {
        UUID id = UUID.randomUUID();
        when(useCases.finish(eq(new RideId(id)), any(), any())).thenThrow(
                new DependencyUnreachableException(Dependency.ZONES, "down"));
        assertCode(finishRide(id), 503, "ZONES_UNREACHABLE");
    }

    @Test
    void finishWithoutDestinationIs400() {
        var result = mvc.post().uri("/api/v1/rides/{id}/finish", UUID.randomUUID())
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .contentType(MediaType.APPLICATION_JSON).content("{}")
                .exchange();

        assertThat(result).hasStatus(400);
        verifyNoInteractions(useCases);
    }

    @Test
    void getErrors() {
        UUID missing = UUID.randomUUID();
        UUID foreign = UUID.randomUUID();
        when(useCases.get(eq(new RideId(missing)), any())).thenThrow(new RideNotFoundException("no"));
        when(useCases.get(eq(new RideId(foreign)), any())).thenThrow(new RideAccessDeniedException("no"));

        assertCode(mvc.get().uri("/api/v1/rides/{id}", missing)
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER").exchange(), 404, "RIDE_NOT_FOUND");
        assertCode(mvc.get().uri("/api/v1/rides/{id}", foreign)
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER").exchange(), 403, "FORBIDDEN");
    }

    @Test
    void listReturnsAPageThatFollowsTheContract() throws Exception {
        when(useCases.list(eq(Optional.of(RideStatus.FINISHED)), eq(new PageQuery(1, 5)), any()))
                .thenReturn(new PageResult<>(List.of(finished()), 1, 5, 6));

        var result = mvc.get().uri("/api/v1/rides?status=FINISHED&page=1&size=5")
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER").exchange();

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.total").isEqualTo(6);
        Contracts.assertMatchesApiSchema("RidePage", result.getResponse().getContentAsString());
    }

    @Test
    void listWithATooBigPageIs400() {
        var result = mvc.get().uri("/api/v1/rides?size=101")
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER").exchange();

        assertThat(result).hasStatus(400);
        verifyNoInteractions(useCases);
    }

    @Test
    void errorsCarryTheCorrelationId() {
        UUID id = UUID.randomUUID();
        UUID correlation = UUID.randomUUID();
        when(useCases.get(eq(new RideId(id)), any())).thenThrow(new RideNotFoundException("no"));

        var result = mvc.get().uri("/api/v1/rides/{id}", id)
                .header("X-User-Id", USER.toString()).header("X-Roles", "USER")
                .header("X-Correlation-Id", correlation.toString()).exchange();

        assertThat(result).hasHeader("X-Correlation-Id", correlation.toString());
        assertThat(result).bodyJson().extractingPath("$.correlationId").isEqualTo(correlation.toString());
    }

    private static void assertCode(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    }
}
