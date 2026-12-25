package com.urbanmove.rides;

import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.application.port.out.AvailabilityGateway;
import com.urbanmove.rides.application.port.out.ReservationGateway;
import com.urbanmove.rides.application.port.out.ResourceAvailability;
import com.urbanmove.rides.application.port.out.ZoneGateway;
import com.urbanmove.rides.application.port.out.ZoneInfo;
import com.urbanmove.rides.contract.Contracts;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.ZoneId;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Flujo completo por HTTP contra PostgreSQL real: iniciar sin reserva, repetir con la misma clave, finalizar y
 * comprobar que el outbox tiene los dos eventos conforme a su contrato. Los otros servicios son dobles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "urbanmove.auth.dev-headers=true")
class RideFlowIntegrationTest {

    private static final UUID ORIGIN = UUID.fromString("11112222-3333-4444-5555-666677778888");
    private static final UUID DESTINATION = UUID.fromString("22223333-4444-4555-8666-777788889999");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MeterRegistry meterRegistry;

    @MockitoBean
    ReservationGateway reservations;

    @MockitoBean
    AvailabilityGateway availability;

    @MockitoBean
    ZoneGateway zones;

    private final UUID user = UUID.randomUUID();
    private final UUID resource = UUID.randomUUID();
    private final JsonMapper json = JsonMapper.builder().build();

    @BeforeEach
    void setUp() {
        jdbc.sql("DELETE FROM idempotency_key").update();
        jdbc.sql("DELETE FROM outbox").update();
        jdbc.sql("DELETE FROM ride").update();
        when(availability.availabilityOf(new ResourceId(resource)))
                .thenReturn(Optional.of(new ResourceAvailability(true, new ZoneId(ORIGIN))));
        when(zones.find(new ZoneId(DESTINATION)))
                .thenReturn(Optional.of(new ZoneInfo(new ZoneId(DESTINATION), true)));
    }

    private MvcTestResult start(String key) {
        return mvc.post().uri("/api/v1/rides")
                .header("X-User-Id", user.toString()).header("X-Roles", "USER")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content("{\"resourceId\":\"" + resource + "\"}")
                .exchange();
    }

    private MvcTestResult finish(String rideId) {
        return mvc.post().uri("/api/v1/rides/{id}/finish", rideId)
                .header("X-User-Id", user.toString()).header("X-Roles", "USER")
                .contentType(MediaType.APPLICATION_JSON).content("{\"destinationZoneId\":\"" + DESTINATION + "\"}")
                .exchange();
    }

    private List<String> outbox() {
        return jdbc.sql("SELECT envelope::text FROM outbox ORDER BY occurred_at").query(String.class).list();
    }

    @Test
    void startFinishAndPublishBothEvents() throws Exception {
        double startedBefore = meterRegistry.get("rides_started_total").tag("service", "viajes").counter().count();
        double finishedBefore = meterRegistry.get("rides_finished_total").tag("service", "viajes").counter().count();

        MvcTestResult started = start("key-1");
        assertThat(started).hasStatus(201);
        String rideId = json.readTree(started.getResponse().getContentAsString()).get("id").asString();

        MvcTestResult again = start("key-1");
        assertThat(again).hasStatus(201);
        assertThat(json.readTree(again.getResponse().getContentAsString()).get("id").asString())
                .as("misma clave, mismo viaje").isEqualTo(rideId);

        MvcTestResult finished = finish(rideId);
        assertThat(finished).hasStatus(200);
        assertThat(finished).bodyJson().extractingPath("$.status").isEqualTo("FINISHED");
        Contracts.assertMatchesApiSchema("Ride", finished.getResponse().getContentAsString());

        assertThat(meterRegistry.get("rides_started_total").tag("service", "viajes").counter().count())
                .isEqualTo(startedBefore + 1.0);
        assertThat(meterRegistry.get("rides_finished_total").tag("service", "viajes").counter().count())
                .isEqualTo(finishedBefore + 1.0);

        List<String> events = outbox();
        assertThat(events).hasSize(2);
        Contracts.assertValidEvent("RideStarted", events.get(0));
        Contracts.assertValidEvent("RideFinished", events.get(1));
        assertThat(json.readTree(events.get(1)).get("payload").get("rideId").asString()).isEqualTo(rideId);

        assertThat(finish(rideId)).hasStatus(409);
    }

    @Test
    void ifZonesIsDownTheRideStaysInProgressAndNothingIsPublished() throws Exception {
        MvcTestResult started = start("key-2");
        String rideId = json.readTree(started.getResponse().getContentAsString()).get("id").asString();
        double finishedBefore = meterRegistry.get("rides_finished_total").tag("service", "viajes").counter().count();
        when(zones.find(any())).thenThrow(new DependencyUnreachableException(Dependency.ZONES, "down"));

        MvcTestResult result = finish(rideId);

        assertThat(result).hasStatus(503);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("ZONES_UNREACHABLE");
        assertThat(jdbc.sql("SELECT status FROM ride").query(String.class).single()).isEqualTo("IN_PROGRESS");
        assertThat(outbox()).hasSize(1);
        assertThat(meterRegistry.get("rides_finished_total").tag("service", "viajes").counter().count())
                .isEqualTo(finishedBefore);
    }

    @Test
    void aSecondRideWithTheSameResourceIsRejectedByTheDatabase() {
        assertThat(start("key-3")).hasStatus(201);

        MvcTestResult second = mvc.post().uri("/api/v1/rides")
                .header("X-User-Id", UUID.randomUUID().toString()).header("X-Roles", "USER")
                .header("Idempotency-Key", "key-4")
                .contentType(MediaType.APPLICATION_JSON).content("{\"resourceId\":\"" + resource + "\"}")
                .exchange();

        assertThat(second).hasStatus(409);
        assertThat(second).bodyJson().extractingPath("$.code").isEqualTo("RESOURCE_UNAVAILABLE");
        assertThat(outbox()).hasSize(1);
    }
}
