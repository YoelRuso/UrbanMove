package com.urbanmove.telemetry.domain;

import com.urbanmove.telemetry.domain.exception.InvalidDistanceException;
import com.urbanmove.telemetry.domain.model.Telemetry;
import com.urbanmove.telemetry.domain.policy.BatteryConsumptionPolicy;
import com.urbanmove.telemetry.domain.policy.TelemetryEventPolicy;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TelemetryTest {

    private static final Instant START = Instant.parse("2026-12-30T10:00:00Z");
    private static final UUID RESOURCE = UUID.randomUUID();
    private static final UUID ORIGIN = UUID.randomUUID();
    private static final UUID DESTINATION = UUID.randomUUID();

    private final Telemetry fresh = Telemetry.initialize(RESOURCE, ORIGIN, START);

    @Test
    void consumesOnePointPerStartedMinute() {
        BatteryConsumptionPolicy policy = new BatteryConsumptionPolicy();

        assertThat(policy.calculateConsumption(0)).isZero();
        assertThat(policy.calculateConsumption(60)).isEqualTo(1);
        assertThat(policy.calculateConsumption(61)).isEqualTo(2);
        assertThat(policy.calculateConsumption(Long.MAX_VALUE)).isEqualTo(100);
    }

    @Test
    void rideUpdatesBatteryZoneDistanceAndUses() {
        Telemetry after = fresh.registerRide(DESTINATION, 2_000, 10, START.plusSeconds(600));

        assertThat(after.getBatteryPercent()).isEqualTo(90);
        assertThat(after.getCurrentZoneId()).isEqualTo(DESTINATION);
        assertThat(after.getAccumulatedDistance()).isEqualTo(2_000);
        assertThat(after.getUsesSinceLastInspection()).isEqualTo(1);
    }

    @Test
    void batteryNeverGoesBelowZero() {
        assertThat(fresh.registerRide(DESTINATION, 0, 150, START.plusSeconds(1)).getBatteryPercent()).isZero();
    }

    @Test
    void rideOlderThanLastRechargeDoesNotDrain() {
        Telemetry recharged = fresh.recharge(100, START.plusSeconds(1_000));

        Telemetry after = recharged.registerRide(DESTINATION, 500, 10, START.plusSeconds(500));

        assertThat(after.getBatteryPercent()).isEqualTo(100);
        assertThat(after.getAccumulatedDistance()).isEqualTo(500);
        assertThat(after.getCurrentZoneId()).isEqualTo(ORIGIN);
        assertThat(after.getLastUpdated()).isEqualTo(START.plusSeconds(1_000));
    }

    @Test
    void rideOlderThanLastInspectionDoesNotCountAsUse() {
        Telemetry inspected = fresh.registerInspection(START.plusSeconds(1_000));

        Telemetry after = inspected.registerRide(DESTINATION, 500, 10, START.plusSeconds(500));

        assertThat(after.getUsesSinceLastInspection()).isZero();
    }

    @Test
    void staleRelocationRechargeAndInspectionChangeNothing() {
        Telemetry current = fresh.recharge(100, START.plusSeconds(100)).registerInspection(START.plusSeconds(100));

        assertThat(current.relocate(DESTINATION, START)).isSameAs(current);
        assertThat(current.recharge(50, START.plusSeconds(50))).isSameAs(current);
        assertThat(current.registerInspection(START.plusSeconds(50))).isSameAs(current);
    }

    @Test
    void rejectsNegativeDistance() {
        assertThatThrownBy(() -> fresh.registerRide(DESTINATION, -1, 0, START))
                .isInstanceOf(InvalidDistanceException.class);
    }

    @Test
    void detectsLowBatteryOnlyWhenCrossingTheThreshold() {
        TelemetryEventPolicy policy = new TelemetryEventPolicy();
        Telemetry low = fresh.registerRide(DESTINATION, 0, 80, START.plusSeconds(1));
        Telemetry lower = low.registerRide(DESTINATION, 0, 5, START.plusSeconds(2));

        assertThat(policy.detectEvents(fresh, low)).hasSize(1);
        assertThat(policy.detectEvents(low, lower)).isEmpty();
    }
}
