package com.urbanmove.reservations.adapter.out.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;
import com.urbanmove.reservations.adapter.out.http.AvailabilityCircuitBreaker.State;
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
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Prueba el cliente HTTP contra un servidor real en local: identidad, timeouts, reintentos y circuit breaker. */
class AvailabilityClientTest {

    private static final ResourceId RESOURCE = new ResourceId(UUID.randomUUID());
    private static final String AVAILABLE_JSON =
            "{\"reservable\":true,\"zoneId\":\"22223333-4444-4555-8666-777788889999\"}";

    private HttpServer server;
    private ExecutorService executor;
    private volatile Headers received;
    private final Queue<StubResponse> responses = new ConcurrentLinkedQueue<>();
    private final AtomicInteger requests = new AtomicInteger();

    @AfterEach
    void stop() {
        RequestContextHolder.resetRequestAttributes();
        responses.clear();
        requests.set(0);
        if (server != null) {
            server.stop(0);
        }
        if (executor != null) {
            executor.shutdownNow();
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
        AvailabilityClient client = clientFor(200, AVAILABLE_JSON, Duration.ZERO);

        client.availabilityOf(RESOURCE);

        assertThat(received.getFirst("Authorization")).isEqualTo("Bearer test-token");
        assertThat(received.getFirst("X-User-Id")).isEqualTo("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
        assertThat(received.getFirst("X-Roles")).isEqualTo("USER");
        assertThat(received.containsKey("X-Other")).isFalse();
    }

    @Test
    void outsideARequestItSendsNoIdentity() throws IOException {
        AvailabilityClient client = clientFor(200, AVAILABLE_JSON, Duration.ZERO);

        client.availabilityOf(RESOURCE);

        assertThat(received.containsKey("Authorization")).isFalse();
        assertThat(received.containsKey("X-User-Id")).isFalse();
    }

    @Test
    void readsReservableAndZone() throws IOException {
        AvailabilityClient client = clientFor(200,
                "{\"resourceId\":\"" + RESOURCE.value() + "\",\"reservable\":true,\"state\":\"AVAILABLE\",\"zoneId\":\"22223333-4444-4555-8666-777788889999\"}",
                Duration.ZERO);

        assertThat(client.availabilityOf(RESOURCE))
                .contains(new ResourceAvailability(true, new ZoneRef(UUID.fromString("22223333-4444-4555-8666-777788889999"))));
    }

    @Test
    void unknownResourceIsEmptyWithoutRetrying() throws IOException {
        AvailabilityClient client = clientFor(404, "", Duration.ZERO);

        assertThat(client.availabilityOf(RESOURCE)).isEmpty();
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    void retriesTwiceAfterServerErrors() throws IOException {
        AvailabilityClient client = startServer(new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10),
                Clock.systemUTC()));
        responses.add(new StubResponse(503, "", Duration.ZERO));
        responses.add(new StubResponse(500, "", Duration.ZERO));
        responses.add(new StubResponse(200, AVAILABLE_JSON, Duration.ZERO));

        assertThat(client.availabilityOf(RESOURCE)).isPresent();
        assertThat(requests.get()).isEqualTo(3);
    }

    @Test
    void serverErrorExhaustsRetriesAndIsUnreachable() throws IOException {
        AvailabilityClient client = clientFor(500, "", Duration.ZERO);

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
        assertThat(requests.get()).isEqualTo(3);
    }

    @Test
    void slowAnswerRetriesAndIsUnreachable() throws IOException {
        AvailabilityClient client = clientFor(200, AVAILABLE_JSON, Duration.ofSeconds(1));

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
        assertThat(requests.get()).isEqualTo(3);
    }

    @Test
    void clientErrorIsUnreachableWithoutRetrying() throws IOException {
        AvailabilityClient client = clientFor(401, "", Duration.ZERO);

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    void refusedConnectionIsUnreachable() {
        AvailabilityClient client = new AvailabilityClient("http://127.0.0.1:1", Duration.ofMillis(300),
                Duration.ofMillis(300), 2, Duration.ZERO,
                new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10), Clock.systemUTC()));

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE)).isInstanceOf(AvailabilityUnreachableException.class);
    }

    @Test
    void opensCircuitBreakerAndRecoversAfterOpenDuration() throws IOException {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-16T10:00:00Z"));
        AvailabilityCircuitBreaker breaker = new AvailabilityCircuitBreaker(4, 50, Duration.ofSeconds(10), clock);
        AvailabilityClient client = startServer(breaker);
        for (int i = 0; i < 12; i++) {
            responses.add(new StubResponse(503, "", Duration.ZERO));
        }

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> client.availabilityOf(RESOURCE))
                    .isInstanceOf(AvailabilityUnreachableException.class);
        }
        assertThat(breaker.state()).isEqualTo(State.OPEN);
        int callsWhenOpened = requests.get();

        assertThatThrownBy(() -> client.availabilityOf(RESOURCE))
                .isInstanceOf(AvailabilityUnreachableException.class)
                .hasMessageContaining("circuit breaker is open");
        assertThat(requests.get()).as("sin peticiones HTTP cuando el circuit breaker está abierto")
                .isEqualTo(callsWhenOpened);

        clock.advance(Duration.ofSeconds(10));
        responses.clear();
        responses.add(new StubResponse(200, AVAILABLE_JSON, Duration.ZERO));

        assertThat(client.availabilityOf(RESOURCE)).isPresent();
        assertThat(breaker.state()).isEqualTo(State.CLOSED);
    }

    private AvailabilityClient clientFor(int status, String body, Duration delay) throws IOException {
        AvailabilityClient client = startServer(new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10),
                Clock.systemUTC()));
        for (int i = 0; i < 5; i++) {
            responses.add(new StubResponse(status, body, delay));
        }
        return client;
    }

    private AvailabilityClient startServer(AvailabilityCircuitBreaker breaker) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/availability/" + RESOURCE.value(), exchange -> {
            requests.incrementAndGet();
            received = exchange.getRequestHeaders();
            StubResponse next = responses.poll();
            if (next == null) {
                next = new StubResponse(500, "", Duration.ZERO);
            }
            if (!next.delay().isZero()) {
                try {
                    Thread.sleep(next.delay());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = next.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(next.status(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
        return new AvailabilityClient("http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMillis(300),
                Duration.ofMillis(300), 2, Duration.ZERO, breaker);
    }

    private record StubResponse(int status, String body, Duration delay) {
    }

    private static final class MutableClock extends Clock {

        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration delta) {
            this.current = this.current.plus(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
