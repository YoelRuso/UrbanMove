package com.urbanmove.maintenance.adapter.out.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.urbanmove.maintenance.application.AvailabilityUnreachableException;
import com.urbanmove.maintenance.application.port.out.VehicleStates;
import com.urbanmove.maintenance.config.CorrelationId;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de salida HTTP hacia Disponibilidad: {@code GET /api/v1/availability/{resourceId}}.
 *
 * <p>Aplica lo acordado en docs/06-estandares/estandares-transversales.md: timeouts cortos, 2 reintentos
 * con espera creciente ante timeout, error de red o 5xx, circuit breaker (50 % de 10 llamadas, 10 s abierto)
 * y fallo cerrado con {@link AvailabilityUnreachableException} (503).
 *
 * <p>Reenvía {@code X-Correlation-Id} y la identidad de la petición en curso ({@code Authorization} y, con
 * el perfil local de cabeceras, {@code X-User-Id} y {@code X-Roles}).
 */
@Component
class AvailabilityClient implements VehicleStates {

    /** Cabeceras con la identidad de quien hace la petición (ADR 0004 y perfil local de cabeceras). */
    static final List<String> IDENTITY_HEADERS = List.of(HttpHeaders.AUTHORIZATION, "X-User-Id", "X-Roles");

    private static final Logger LOG = LoggerFactory.getLogger(AvailabilityClient.class);

    private final RestClient http;
    private final int retries;
    private final Duration retryBackoff;
    private final AvailabilityCircuitBreaker circuitBreaker;

    @Autowired
    AvailabilityClient(@Value("${urbanmove.availability.base-url}") String baseUrl,
                       @Value("${urbanmove.availability.connect-timeout}") Duration connectTimeout,
                       @Value("${urbanmove.availability.read-timeout}") Duration readTimeout,
                       @Value("${urbanmove.availability.retries}") int retries,
                       @Value("${urbanmove.availability.retry-backoff}") Duration retryBackoff,
                       @Value("${urbanmove.availability.circuit-breaker.window-size}") int windowSize,
                       @Value("${urbanmove.availability.circuit-breaker.failure-rate-threshold}") int failureRateThreshold,
                       @Value("${urbanmove.availability.circuit-breaker.open-duration}") Duration openDuration,
                       Clock clock) {
        this(baseUrl, connectTimeout, readTimeout, retries, retryBackoff,
                new AvailabilityCircuitBreaker(windowSize, failureRateThreshold, openDuration, clock));
    }

    AvailabilityClient(String baseUrl, Duration connectTimeout, Duration readTimeout, int retries,
                       Duration retryBackoff, AvailabilityCircuitBreaker circuitBreaker) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.retries = retries;
        this.retryBackoff = retryBackoff;
        this.circuitBreaker = circuitBreaker;
    }

    @Override
    public Optional<String> stateOf(UUID resourceId) {
        if (!circuitBreaker.tryAcquire()) {
            throw new AvailabilityUnreachableException("Availability circuit breaker is open");
        }
        try {
            Optional<String> result = fetchWithRetries(resourceId);
            circuitBreaker.recordSuccess();
            return result;
        } catch (RuntimeException e) {
            circuitBreaker.recordFailure();
            throw e;
        }
    }

    private Optional<String> fetchWithRetries(UUID resourceId) {
        int attempt = 0;
        while (true) {
            try {
                return once(resourceId);
            } catch (TransientFailure | RestClientException e) {
                if (attempt >= retries) {
                    throw new AvailabilityUnreachableException("Availability did not answer: " + e.getMessage(), e);
                }
                attempt++;
                LOG.warn("Availability did not answer, retry {} of {}: {}", attempt, retries, e.getMessage());
                pause(retryBackoff.multipliedBy(attempt).toMillis());
            }
        }
    }

    private Optional<String> once(UUID resourceId) {
        return http.get()
                .uri("/api/v1/availability/{resourceId}", resourceId)
                .headers(headers -> {
                    CorrelationId.current().ifPresent(id -> headers.set(CorrelationId.HEADER, id.toString()));
                    forwardIdentity(headers);
                })
                .exchange((request, response) -> {
                    HttpStatusCode status = response.getStatusCode();
                    if (status.value() == 404) {
                        return Optional.empty();
                    }
                    if (status.is5xxServerError()) {
                        throw new TransientFailure("Availability answered " + status.value());
                    }
                    if (!status.is2xxSuccessful()) {
                        throw new AvailabilityUnreachableException("Availability answered " + status.value());
                    }
                    AvailabilityResponse body = response.bodyTo(AvailabilityResponse.class);
                    if (body == null || body.state() == null) {
                        throw new AvailabilityUnreachableException("Availability answered without state");
                    }
                    return Optional.of(body.state());
                });
    }

    /** Copia las cabeceras de identidad de la petición HTTP en curso, si la hay. */
    private static void forwardIdentity(HttpHeaders headers) {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest current = attributes.getRequest();
            for (String name : IDENTITY_HEADERS) {
                String value = current.getHeader(name);
                if (value != null) {
                    headers.set(name, value);
                }
            }
        }
    }

    private static void pause(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AvailabilityUnreachableException("Interrupted while waiting to retry Availability", e);
        }
    }

    /** Fallo transitorio que merece un reintento: Disponibilidad respondió 5xx. */
    private static final class TransientFailure extends RuntimeException {

        TransientFailure(String message) {
            super(message);
        }
    }

    /** Respuesta de Disponibilidad (src/contracts/api/disponibilidad.openapi.yaml). Se ignoran los campos que no se usan. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record AvailabilityResponse(String state) {
    }
}
