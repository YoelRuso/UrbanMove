package com.urbanmove.rides.adapter.out.http;

import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.port.out.ZoneInfo;
import com.urbanmove.rides.domain.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prueba {@link DownstreamGet} a través del cliente de Zonas, contra un servidor real en local: timeouts,
 * reintentos, 404, 5xx e identidad reenviada.
 */
class ZonesClientTest {

    private static final ZoneId ZONE = new ZoneId(UUID.fromString("22223333-4444-4555-8666-777788889999"));
    private static final String ZONE_JSON =
            "{\"id\":\"22223333-4444-4555-8666-777788889999\",\"name\":\"Centro\",\"parkingAllowed\":true}";
    private static final HttpSettings SETTINGS = new HttpSettings(Duration.ofMillis(300), Duration.ofMillis(300), 2,
            Duration.ZERO);

    private FakeService zones;

    @AfterEach
    void stop() {
        RequestContextHolder.resetRequestAttributes();
        MDC.clear();
        if (zones != null) {
            zones.close();
        }
    }

    private ZonesClient client() throws IOException {
        zones = new FakeService("/api/v1/zones/");
        return new ZonesClient(zones.url(), SETTINGS);
    }

    @Test
    void readsTheZone() throws IOException {
        ZonesClient client = client();
        zones.answer(200, ZONE_JSON);

        assertThat(client.find(ZONE)).contains(new ZoneInfo(ZONE, true));
        assertThat(zones.requests()).isEqualTo(1);
    }

    @Test
    void unknownZoneIsEmptyWithoutRetrying() throws IOException {
        ZonesClient client = client();
        zones.answer(404, "");

        assertThat(client.find(ZONE)).isEmpty();
        assertThat(zones.requests()).isEqualTo(1);
    }

    @Test
    void retriesTwiceAfterAServerError() throws IOException {
        ZonesClient client = client();
        zones.answer(503, "").answer(500, "").answer(200, ZONE_JSON);

        assertThat(client.find(ZONE)).isPresent();
        assertThat(zones.requests()).isEqualTo(3);
    }

    @Test
    void afterTwoRetriesItIsUnreachable() throws IOException {
        ZonesClient client = client();
        zones.answer(500, "");

        assertThatThrownBy(() -> client.find(ZONE))
                .isInstanceOf(DependencyUnreachableException.class)
                .extracting(e -> ((DependencyUnreachableException) e).code()).isEqualTo("ZONES_UNREACHABLE");
        assertThat(zones.requests()).isEqualTo(3);
    }

    @Test
    void aSlowAnswerIsRetriedAndThenUnreachable() throws IOException {
        ZonesClient client = client();
        zones.answer(200, ZONE_JSON, Duration.ofSeconds(1));

        assertThatThrownBy(() -> client.find(ZONE)).isInstanceOf(DependencyUnreachableException.class);
        assertThat(zones.requests()).isEqualTo(3);
    }

    @Test
    void aClientErrorIsUnreachableWithoutRetrying() throws IOException {
        ZonesClient client = client();
        zones.answer(401, "");

        assertThatThrownBy(() -> client.find(ZONE)).isInstanceOf(DependencyUnreachableException.class);
        assertThat(zones.requests()).isEqualTo(1);
    }

    @Test
    void anAnswerWithoutParkingAllowedIsUnreachable() throws IOException {
        ZonesClient client = client();
        zones.answer(200, "{\"id\":\"22223333-4444-4555-8666-777788889999\",\"name\":\"Centro\"}");

        assertThatThrownBy(() -> client.find(ZONE)).isInstanceOf(DependencyUnreachableException.class);
    }

    @Test
    void refusedConnectionIsUnreachable() {
        ZonesClient client = new ZonesClient("http://127.0.0.1:1", SETTINGS);

        assertThatThrownBy(() -> client.find(ZONE)).isInstanceOf(DependencyUnreachableException.class);
    }

    @Test
    void forwardsTheCorrelationIdAndTheIdentityOfTheCurrentRequest() throws IOException {
        MockHttpServletRequest incoming = new MockHttpServletRequest();
        incoming.addHeader("Authorization", "Bearer test-token");
        incoming.addHeader("X-User-Id", "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
        incoming.addHeader("X-Roles", "USER");
        incoming.addHeader("X-Other", "not forwarded");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(incoming));
        MDC.put("correlationId", "c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f");
        ZonesClient client = client();
        zones.answer(200, ZONE_JSON);

        client.find(ZONE);

        assertThat(zones.lastHeaders().getFirst("Authorization")).isEqualTo("Bearer test-token");
        assertThat(zones.lastHeaders().getFirst("X-User-Id")).isEqualTo("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
        assertThat(zones.lastHeaders().getFirst("X-Roles")).isEqualTo("USER");
        assertThat(zones.lastHeaders().getFirst("X-Correlation-Id")).isEqualTo("c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f");
        assertThat(zones.lastHeaders().containsKey("X-Other")).isFalse();
    }
}
