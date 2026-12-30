package com.urbanmove.telemetry.domain.model;

import com.urbanmove.telemetry.domain.exception.InvalidBatteryPercentException;
import com.urbanmove.telemetry.domain.exception.InvalidDistanceException;
import com.urbanmove.telemetry.domain.exception.InvalidUsesException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Telemetría de un recurso. Inmutable: cada operación devuelve un estado nuevo.
 *
 * <p>El bus no garantiza el orden, así que las operaciones comparan la fecha del hecho: un viaje anterior
 * a la última recarga no gasta batería, uno anterior a la última revisión no suma usos y solo un hecho
 * más reciente cambia la zona. Limitación: una recarga o revisión que llega después de un viaje posterior
 * a ella borra también el gasto de ese viaje, porque no se guarda la lista de viajes.
 */
public class Telemetry {

    private static final int FULL_BATTERY = 100;

    private final UUID resourceId;
    private final int batteryPercent;
    private final UUID currentZoneId;
    private final long accumulatedDistanceMeters;
    private final int usesSinceLastInspection;
    private final Instant lastUpdated;
    private final Instant lastCharged;
    private final Instant lastInspected;

    public Telemetry(
            UUID resourceId,
            int batteryPercent,
            UUID currentZoneId,
            long accumulatedDistanceMeters,
            int usesSinceLastInspection,
            Instant lastUpdated,
            Instant lastCharged,
            Instant lastInspected) {

        if (batteryPercent < 0 || batteryPercent > FULL_BATTERY) {
            throw new InvalidBatteryPercentException(batteryPercent);
        }
        if (accumulatedDistanceMeters < 0) {
            throw new InvalidDistanceException(accumulatedDistanceMeters);
        }
        if (usesSinceLastInspection < 0) {
            throw new InvalidUsesException(usesSinceLastInspection);
        }

        this.resourceId = Objects.requireNonNull(resourceId, "resourceId");
        this.batteryPercent = batteryPercent;
        this.currentZoneId = Objects.requireNonNull(currentZoneId, "currentZoneId");
        this.accumulatedDistanceMeters = accumulatedDistanceMeters;
        this.usesSinceLastInspection = usesSinceLastInspection;
        this.lastUpdated = Objects.requireNonNull(lastUpdated, "lastUpdated");
        this.lastCharged = lastCharged;
        this.lastInspected = lastInspected;
    }

    /** Recurso recién puesto en servicio: batería completa, sin distancia ni usos. */
    public static Telemetry initialize(UUID resourceId, UUID zoneId, Instant at) {
        return new Telemetry(resourceId, FULL_BATTERY, zoneId, 0, 0, at, null, null);
    }

    public Telemetry registerRide(UUID destinationZoneId, long distanceMeters, int batteryConsumed, Instant endedAt) {
        if (distanceMeters < 0) {
            throw new InvalidDistanceException(distanceMeters);
        }
        if (batteryConsumed < 0) {
            throw new IllegalArgumentException("Battery consumption cannot be negative: " + batteryConsumed);
        }
        int battery = isAfter(endedAt, lastCharged)
                ? Math.max(0, batteryPercent - batteryConsumed) : batteryPercent;
        int uses = isAfter(endedAt, lastInspected) ? usesSinceLastInspection + 1 : usesSinceLastInspection;
        UUID zone = endedAt.isBefore(lastUpdated) ? currentZoneId : destinationZoneId;
        return new Telemetry(resourceId, battery, zone, accumulatedDistanceMeters + distanceMeters, uses,
                latest(endedAt), lastCharged, lastInspected);
    }

    public Telemetry relocate(UUID newZoneId, Instant at) {
        if (at.isBefore(lastUpdated)) {
            return this;
        }
        return new Telemetry(resourceId, batteryPercent, newZoneId, accumulatedDistanceMeters,
                usesSinceLastInspection, at, lastCharged, lastInspected);
    }

    public Telemetry recharge(int newBatteryPercent, Instant at) {
        if (!isAfter(at, lastCharged)) {
            return this;
        }
        return new Telemetry(resourceId, newBatteryPercent, currentZoneId, accumulatedDistanceMeters,
                usesSinceLastInspection, latest(at), at, lastInspected);
    }

    public Telemetry registerInspection(Instant at) {
        if (!isAfter(at, lastInspected)) {
            return this;
        }
        return new Telemetry(resourceId, batteryPercent, currentZoneId, accumulatedDistanceMeters, 0,
                latest(at), lastCharged, at);
    }

    private static boolean isAfter(Instant at, Instant reference) {
        return reference == null || at.isAfter(reference);
    }

    private Instant latest(Instant at) {
        return at.isAfter(lastUpdated) ? at : lastUpdated;
    }

    public UUID getResourceId() {
        return resourceId;
    }

    public int getBatteryPercent() {
        return batteryPercent;
    }

    public UUID getCurrentZoneId() {
        return currentZoneId;
    }

    public long getAccumulatedDistance() {
        return accumulatedDistanceMeters;
    }

    public int getUsesSinceLastInspection() {
        return usesSinceLastInspection;
    }

    public Instant getLastUpdated() {
        return lastUpdated;
    }

    public Instant getLastCharged() {
        return lastCharged;
    }

    public Instant getLastInspected() {
        return lastInspected;
    }
}
