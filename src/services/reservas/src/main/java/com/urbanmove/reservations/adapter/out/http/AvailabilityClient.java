package com.urbanmove.reservations.adapter.out.http;

import com.urbanmove.reservations.application.AvailabilityUnreachableException;
import com.urbanmove.reservations.application.port.out.ResourceAvailability;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.config.CorrelationId;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.ZoneRef;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de salida HTTP hacia Disponibilidad: {@code GET /api/v1/availability/{resourceId}}.
 *
 * <p>Ante timeout, error de red o respuesta 5xx falla cerrado: lanza
 * {@link AvailabilityUnreachableException} y no se reserva. Reenvía {@code X-Correlation-Id}.
 *
 * <p>Reenvía la identidad de la petición en curso, como se acordó en
 * docs/06-estandares/estandares-transversales.md: {@code Authorization} y, con el perfil local de cabeceras,
 * {@code X-User-Id} y {@code X-Roles}. Sin ella, Disponibilidad responde 401.
 *
 * <p>Faltan los reintentos y el circuit breaker.
 */
@Component
class AvailabilityClient implements ResourceGateway {

    /** Cabeceras con la identidad de quien hace la petición (ADR 0004 y perfil local de cabeceras). */
    static final List<String> IDENTITY_HEADERS = List.of(HttpHeaders.AUTHORIZATION, "X-User-Id", "X-Roles");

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
                    .headers(headers -> {
                        CorrelationId.current().ifPresent(id -> headers.set(CorrelationId.HEADER, id.toString()));
                        forwardIdentity(headers);
                    })
                    .exchange((request, response) -> {
                        HttpStatusCode status = response.getStatusCode();
                        if (status.value() == 404) {
                            return Optional.empty();
                        }
                        if (!status.is2xxSuccessful()) {
                            throw new AvailabilityUnreachableException("Availability answered " + status.value());
                        }
                        AvailabilityResponse body = response.bodyTo(AvailabilityResponse.class);
                        if (body == null || body.zoneId() == null) {
                            throw new AvailabilityUnreachableException("Availability answered without zoneId");
                        }
                        return Optional.of(new ResourceAvailability(body.reservable(), new ZoneRef(body.zoneId())));
                    });
        } catch (RestClientException e) {
            throw new AvailabilityUnreachableException("Availability did not answer", e);
        }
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

    /** Respuesta de Disponibilidad (src/contracts/api/disponibilidad.openapi.yaml). Se ignoran los campos que no se usan. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record AvailabilityResponse(boolean reservable, UUID zoneId) {
    }
}
