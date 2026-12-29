package com.urbanmove.rides.adapter.out.http;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Timeouts y reintentos comunes a las llamadas síncronas de Viajes (docs/06-estandares/estandares-transversales.md):
 * conexión 1 s, lectura 2 s y 2 reintentos con espera creciente, porque todas son GET.
 */
@Component
record HttpSettings(@Value("${urbanmove.http.connect-timeout}") Duration connectTimeout,
                    @Value("${urbanmove.http.read-timeout}") Duration readTimeout,
                    @Value("${urbanmove.http.retries}") int retries,
                    @Value("${urbanmove.http.retry-backoff}") Duration retryBackoff) {
}
