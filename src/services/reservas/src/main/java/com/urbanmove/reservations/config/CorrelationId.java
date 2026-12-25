package com.urbanmove.reservations.config;

import org.slf4j.MDC;

import java.util.Optional;
import java.util.UUID;

/**
 * Identificador de correlación de la petición en curso (docs/03-eventos/sobre-comun.md). Lo fija
 * {@code CorrelationIdFilter} al entrar la petición y lo leen los adaptadores: logs, errores, llamadas a
 * otros servicios y eventos.
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    private CorrelationId() {
    }

    public static Optional<UUID> current() {
        String value = MDC.get(MDC_KEY);
        return value == null ? Optional.empty() : Optional.of(UUID.fromString(value));
    }

    /** El de la petición en curso o, fuera de una petición, uno nuevo. */
    public static UUID currentOrNew() {
        return current().orElseGet(UUID::randomUUID);
    }
}
