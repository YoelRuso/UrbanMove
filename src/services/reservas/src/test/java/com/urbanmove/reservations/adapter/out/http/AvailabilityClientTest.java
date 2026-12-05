package com.urbanmove.reservations.adapter.out.http;

import com.sun.net.httpserver.HttpServer;
import com.urbanmove.reservations.application.AvailabilityUnreachableException;
import com.urbanmove.reservations.application.port.out.ResourceAvailability;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.ZoneRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Prueba el cliente HTTP contra un servidor real en local que imita a Disponibilidad. */
class AvailabilityClientTest {

    private static final ResourceId RESOURCE = new ResourceId(UUID.randomUUID());

    private HttpServer server;
    /** Cabeceras de la última petición que recibió el servidor falso. */
    private volatile com.sun.net.httpserver.Headers received;

    @AfterEach
    void stop() {
        RequestContextHolder.resetRequestAttributes();
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void forwardsTheIdentityOfTheCurrentRequest() throws IOException {
        MockHttpServletRequest incoming = new MockHttpServletRequest();
        incoming.addHeader("Authorization", "Bearer test-token");
        incoming.addHeader("X-User-Id", "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
        incoming.addHeader("X-Roles", "USER");
        incoming.addHeader("X-Other", "not forwarded");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(incoming));
        AvailabilityClient client = clientFor(200,
                "{\"reservable\":true,\"zoneId\":\"22223333-4444-4555-8666-777788889999\"}", Duration.ZERO);

        client.availabilityOf(RESOURCE);

        assertThat(received.getFirst("Authorization")).isEqualTo("Bearer test-token");
        assertThat(received.getFirst("X-User-Id")).isEqualTo("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
        assertThat(received.getFirst("X-Roles")).isEqualTo("USER");
        assertThat(received.containsKey("X-Other")).isFalse();
    }

    @Test
    void outsideARequestItSendsNoIdentity() throws IOException {
        AvailabilityClient client = clientFor(200,
                "{\"reservable\":true,\"zoneId\":\"22223333-4444-4555-8666-777788889999\"}", Duration.ZERO);

        client.availabilityOf(RESOURCE);

        assertThat(received.containsKey("Authorization")).isFalse();
        assertThat(received.containsKey("X-User-Id")).isFalse();
    }

    @Test
    void readsReservableAndZone() throws IOException {
        AvailabilityClient client = clientFor(200,
                "{\"resourceId\":\"" + RESOURCE.value() + "\",\"reservable\":true,\"state\":\"AVAILABLE\",\"zoneId\":\"22223333-4444-4555-8666-777788889999\"}",
                Duration.ZERO);

        assertThat(client.availabilityOf(RESOURCE)).contains(new ResourceAvailability(true, new ZoneRef(UUID.fromString("22223333-4444-4555-8666-777788889999"))));
    }

    @Test
    void unknownResourceIsEmpty() throws IOException {
        assertThat(clientFor(404, "", Duration.ZERO).availabilityOf(RESOURCE)).isEmpty();
    }

    @Test
    void serverErrorIsUnreachable() throws IOException {
        AvailabilityClient client = clientFor(500, "", Duration.ZERO);

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
    }

    @Test
    void slowAnswerIsUnreachable() throws IOException {
        AvailabilityClient client = clientFor(200, "{\"reservable\":true,\"zoneId\":\"22223333-4444-4555-8666-777788889999\"}", Duration.ofSeconds(2));

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
    }

    @Test
    void refusedConnectionIsUnreachable() {
        AvailabilityClient client = new AvailabilityClient("http://127.0.0.1:1", Duration.ofMillis(300),
                Duration.ofMillis(300));

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
    }

    private AvailabilityClient clientFor(int status, String body, Duration delay) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/availability/" + RESOURCE.value(), exchange -> {
            received = exchange.getRequestHeaders();
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
        return new AvailabilityClient("http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMillis(500),
                Duration.ofMillis(500));
    }
}
