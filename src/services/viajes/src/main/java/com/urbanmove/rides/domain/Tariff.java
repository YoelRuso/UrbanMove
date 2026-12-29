package com.urbanmove.rides.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * Fórmula del coste preliminar de la versión 1: una tarifa fija por cada minuto empezado
 * (docs/02-servicios/viajes.md). Con 0,20 EUR por minuto, un viaje de 720 s cuesta 2,40 EUR y uno de 61 s,
 * 0,40 EUR. Es preliminar: la facturación, si se hace, queda fuera de Viajes.
 */
public record Tariff(Money perMinute) {

    private static final long SECONDS_PER_MINUTE = 60;

    public Tariff {
        Objects.requireNonNull(perMinute, "perMinute");
    }

    public Money costOf(Duration duration) {
        if (duration.isNegative()) {
            throw new IllegalArgumentException("duration must be >= 0");
        }
        long startedMinutes = (duration.getSeconds() + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE;
        return perMinute.times(startedMinutes);
    }
}
