package com.urbanmove.reservations.adapter.out.http;

import com.urbanmove.reservations.application.AvailabilityUnreachableException;
import com.urbanmove.reservations.application.port.out.ResourceAvailability;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.ZoneRef;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Optional;

/**
 * Adaptador de salida HTTP hacia Disponibilidad: {@code GET /api/v1/availability/{resourceId}}.
 *
 * <p>Ante timeout, error de red o respuesta 5xx falla cerrado: lanza
 * {@link AvailabilityUnreachableException} y no se reserva. Los timeouts son provisionales.
 *
 * <p>PENDIENTE (decisiones 7 y 9 de la propuesta de contratos): reenviar {@code Authorization} y
 * {@code X-Correlation-Id}, y si se añaden reintentos o circuit breaker.
 */
@Component
class AvailabilityClient implements ResourceGateway {

    private final RestClient http;

    AvailabilityClient(@Value("${urbanmove.availability.base-url}") String baseUrl,
                       @Value("${urbanmove.availability.connect-timeout}") Duration connectTimeout,
                       @Value("${urbanmove.availability.read-timeout}") Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    @Override
    public Optional<ResourceAvailability> availabilityOf(ResourceId resourceId) {
        try {
            return http.get()
                    .uri("/api/v1/availability/{resourceId}", resourceId.value())
                    .exchange((request, response) -> {
                        HttpStatusCode status = response.getStatusCode();
                        if (status.value() == 404) {
                            return Optional.empty();
                        }
                        if (!status.is2xxSuccessful()) {
                            throw new AvailabilityUnreachableException("Availability answered " + status.value());
                        }
                        AvailabilityResponse body = response.bodyTo(AvailabilityResponse.class);
                        if (body == null || body.zoneId() == null || body.zoneId().isBlank()) {
                            throw new AvailabilityUnreachableException("Availability answered without zoneId");
                        }
                        return Optional.of(new ResourceAvailability(body.reservable(), new ZoneRef(body.zoneId())));
                    });
        } catch (RestClientException e) {
            throw new AvailabilityUnreachableException("Availability did not answer", e);
        }
    }

    /** Respuesta de Disponibilidad según la propuesta de API. Se ignoran los campos que no se usan. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record AvailabilityResponse(boolean reservable, String zoneId) {
    }
}
