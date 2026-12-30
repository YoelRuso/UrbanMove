package com.urbanmove.telemetry.application.port.out;

import java.util.UUID;

/**
 * Puerto de salida: distancia de un viaje, que {@code RideFinished} no trae. Las zonas están para cuando
 * el Catálogo de zonas pueda dar distancias.
 */
@FunctionalInterface
public interface DistanceEstimator {

    long estimateMeters(UUID originZoneId, UUID destinationZoneId, long durationSeconds);
}
