package com.urbanmove.telemetry.adapter.out.persistence;

import com.urbanmove.telemetry.domain.model.Telemetry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/** Fila de la tabla {@code vehicle_telemetry}. */
@Entity
@Table(name = "vehicle_telemetry")
class TelemetryEntity {

    @Id
    @Column(name = "resource_id", nullable = false, updatable = false)
    private UUID resourceId;

    @Column(name = "battery_percent", nullable = false)
    private int batteryPercent;

    @Column(name = "current_zone_id", nullable = false)
    private UUID currentZoneId;

    @Column(name = "accumulated_distance", nullable = false)
    private long accumulatedDistance;

    @Column(name = "uses_since_last_inspection", nullable = false)
    private int usesSinceLastInspection;

    @Column(name = "last_updated", nullable = false)
    private Instant lastUpdated;

    @Column(name = "last_recharged_at")
    private Instant lastCharged;

    @Column(name = "last_inspected_at")
    private Instant lastInspected;

    /** Bloqueo optimista: dos cambios simultáneos del mismo recurso no se pisan. */
    @Version
    private Long version;

    protected TelemetryEntity() {
    }

    static TelemetryEntity from(Telemetry telemetry) {
        TelemetryEntity entity = new TelemetryEntity();
        entity.resourceId = telemetry.getResourceId();
        entity.update(telemetry);
        return entity;
    }

    void update(Telemetry telemetry) {
        batteryPercent = telemetry.getBatteryPercent();
        currentZoneId = telemetry.getCurrentZoneId();
        accumulatedDistance = telemetry.getAccumulatedDistance();
        usesSinceLastInspection = telemetry.getUsesSinceLastInspection();
        lastUpdated = telemetry.getLastUpdated();
        lastCharged = telemetry.getLastCharged();
        lastInspected = telemetry.getLastInspected();
    }

    Telemetry toDomain() {
        return new Telemetry(resourceId, batteryPercent, currentZoneId, accumulatedDistance,
                usesSinceLastInspection, lastUpdated, lastCharged, lastInspected);
    }
}
