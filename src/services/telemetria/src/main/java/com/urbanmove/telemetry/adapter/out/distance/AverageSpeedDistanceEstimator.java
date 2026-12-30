package com.urbanmove.telemetry.adapter.out.distance;

import com.urbanmove.telemetry.application.port.out.DistanceEstimator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Estima la distancia como duración por una velocidad media supuesta. */
@Component
class AverageSpeedDistanceEstimator implements DistanceEstimator {

    private static final double KMH_PER_METER_PER_SECOND = 3.6;

    private final double metersPerSecond;

    AverageSpeedDistanceEstimator(@Value("${urbanmove.telemetry.average-speed-kmh}") double speedKmh) {
        this.metersPerSecond = speedKmh / KMH_PER_METER_PER_SECOND;
    }

    @Override
    public long estimateMeters(UUID originZoneId, UUID destinationZoneId, long durationSeconds) {
        return Math.round(durationSeconds * metersPerSecond);
    }
}
