package com.urbanmove.telemetry.domain.policy;

/** Un punto de batería por cada minuto de viaje, contando como entero el minuto empezado. */
public class BatteryConsumptionPolicy {

    private static final int SECONDS_PER_POINT = 60;
    private static final int MAX_POINTS = 100;

    public int calculateConsumption(long durationSeconds) {
        if (durationSeconds < 0) {
            throw new IllegalArgumentException("Duration cannot be negative: " + durationSeconds);
        }
        return (int) Math.min(MAX_POINTS, Math.ceilDiv(durationSeconds, SECONDS_PER_POINT));
    }
}
