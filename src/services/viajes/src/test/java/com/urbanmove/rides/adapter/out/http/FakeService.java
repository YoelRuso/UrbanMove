package com.urbanmove.rides.adapter.out.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Servidor HTTP real en local que imita a otro servicio. Responde, en orden, las respuestas encoladas; la
 * última se repite. Guarda cuántas peticiones recibió y las cabeceras de la última.
 */
final class FakeService implements AutoCloseable {

    record Answer(int status, String body, Duration delay) {
    }

    private final HttpServer server;
    /** Un hilo por petición: una respuesta lenta no retrasa la llegada de los reintentos. */
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Deque<Answer> answers = new ArrayDeque<>();
    private final AtomicInteger requests = new AtomicInteger();
    private volatile Headers lastHeaders;

    FakeService(String path) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> {
            requests.incrementAndGet();
            lastHeaders = exchange.getRequestHeaders();
            Answer answer;
            synchronized (answers) {
                answer = answers.size() > 1 ? answers.poll() : answers.peek();
            }
            try {
                Thread.sleep(answer.delay());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(answer.status(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.setExecutor(executor);
        server.start();
    }

    FakeService answer(int status, String body) {
        return answer(status, body, Duration.ZERO);
    }

    FakeService answer(int status, String body, Duration delay) {
        synchronized (answers) {
            answers.add(new Answer(status, body, delay));
        }
        return this;
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    int requests() {
        return requests.get();
    }

    Headers lastHeaders() {
        return lastHeaders;
    }

    @Override
    public void close() {
        server.stop(0);
        executor.shutdownNow();
    }
}
