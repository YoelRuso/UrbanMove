package com.urbanmove.rides.adapter.out.http;

import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.config.CorrelationId;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * GET hacia otro servicio con lo acordado para todas las llamadas síncronas
 * (docs/06-estandares/estandares-transversales.md):
 *
 * <ul>
 *   <li>Timeouts de conexión y lectura, y reintentos con espera creciente solo ante fallos transitorios
 *       (timeout, error de red o 5xx). Un GET se puede repetir sin efectos.</li>
 *   <li>Reenvía {@code X-Correlation-Id} y la identidad de la petición en curso: {@code Authorization} y, con
 *       el perfil local de cabeceras, {@code X-User-Id} y {@code X-Roles}.</li>
 *   <li>404 es "no existe" y 403, "no es tuyo". Cualquier otra respuesta que no sea 2xx, o agotar los
 *       reintentos, lanza {@link DependencyUnreachableException}: Viajes falla cerrado con 503.</li>
 * </ul>
 */
final class DownstreamGet {

    /** Cabeceras con la identidad de quien hace la petición (ADR 0004 y perfil local de cabeceras). */
    static final List<String> IDENTITY_HEADERS = List.of(HttpHeaders.AUTHORIZATION, "X-User-Id", "X-Roles");

    private static final Logger LOG = LoggerFactory.getLogger(DownstreamGet.class);

    private final Dependency dependency;
    private final RestClient http;
    private final HttpSettings settings;

    DownstreamGet(Dependency dependency, String baseUrl, HttpSettings settings) {
        this.dependency = dependency;
        this.settings = settings;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(settings.connectTimeout());
        requestFactory.setReadTimeout(settings.readTimeout());
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    /**
     * @param forbidden excepción si el otro servicio responde 403
     * @return el cuerpo, o vacío si responde 404
     */
    <T> Optional<T> get(String uriTemplate, Object uriVariable, Class<T> type,
                        Supplier<? extends RuntimeException> forbidden) {
        int attempt = 0;
        while (true) {
            try {
                return once(uriTemplate, uriVariable, type, forbidden);
            } catch (TransientFailure | RestClientException e) {
                if (attempt >= settings.retries()) {
                    throw new DependencyUnreachableException(dependency,
                            dependency + " did not answer: " + e.getMessage(), e);
                }
                attempt++;
                LOG.warn("{} did not answer, retry {} of {}: {}", dependency, attempt, settings.retries(),
                        e.getMessage());
                pause(settings.retryBackoff().multipliedBy(attempt).toMillis());
            }
        }
    }

    private <T> Optional<T> once(String uriTemplate, Object uriVariable, Class<T> type,
                                 Supplier<? extends RuntimeException> forbidden) {
        return http.get()
                .uri(uriTemplate, uriVariable)
                .headers(DownstreamGet::forwardContext)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    if (status == 404) {
                        return Optional.empty();
                    }
                    if (status == 403) {
                        throw forbidden.get();
                    }
                    if (response.getStatusCode().is5xxServerError()) {
                        throw new TransientFailure(dependency + " answered " + status);
                    }
                    if (!response.getStatusCode().is2xxSuccessful()) {
                        throw new DependencyUnreachableException(dependency, dependency + " answered " + status);
                    }
                    T body = response.bodyTo(type);
                    if (body == null) {
                        throw new DependencyUnreachableException(dependency, dependency + " answered without body");
                    }
                    return Optional.of(body);
                });
    }

    /** Copia el {@code X-Correlation-Id} y las cabeceras de identidad de la petición HTTP en curso, si la hay. */
    private static void forwardContext(HttpHeaders headers) {
        CorrelationId.current().ifPresent(id -> headers.set(CorrelationId.HEADER, id.toString()));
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
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to retry", e);
        }
    }

    /** Fallo que merece un reintento: el otro servicio respondió 5xx. */
    private static final class TransientFailure extends RuntimeException {

        TransientFailure(String message) {
            super(message);
        }
    }
}
