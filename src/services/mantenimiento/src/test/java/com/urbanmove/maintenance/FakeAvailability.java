package com.urbanmove.maintenance;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** Disponibilidad de mentira: responde lo mismo sobre cualquier recurso, en un puerto libre. */
public final class FakeAvailability {

    private final HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();
    private volatile int status;
    private volatile String state;
    private volatile String authorization;

    public FakeAvailability() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/api/v1/availability/", exchange -> {
            requests.incrementAndGet();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            byte[] body = ("{\"state\":\"" + state + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        answer("AVAILABLE");
    }

    public String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    /** Desde ahora, todos los recursos están en ese estado. */
    public void answer(String newState) {
        status = 200;
        state = newState;
        requests.set(0);
    }

    /** Desde ahora responde con ese error. */
    public void fail(int newStatus) {
        status = newStatus;
        requests.set(0);
    }

    public int requests() {
        return requests.get();
    }

    /** Cabecera {@code Authorization} de la última petición. */
    public String authorization() {
        return authorization;
    }
}
