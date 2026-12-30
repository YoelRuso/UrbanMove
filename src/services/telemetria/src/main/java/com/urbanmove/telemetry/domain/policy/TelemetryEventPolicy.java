package com.urbanmove.telemetry.domain.policy;

import com.urbanmove.telemetry.domain.event.DomainEvent;
import com.urbanmove.telemetry.domain.event.VehicleBatteryLow;
import com.urbanmove.telemetry.domain.model.Telemetry;

import java.util.ArrayList;
import java.util.List;

public class TelemetryEventPolicy {

    public static final int LOW_BATTERY_THRESHOLD = 20;

    public List<DomainEvent> detectEvents(
            Telemetry previous,
            Telemetry updated) {

        List<DomainEvent> events = new ArrayList<>();

        // La batería ha pasado de estar por encima del umbral a estar por debajo o igual.
        if (previous.getBatteryPercent() > LOW_BATTERY_THRESHOLD
                && updated.getBatteryPercent() <= LOW_BATTERY_THRESHOLD) {

            events.add(new VehicleBatteryLow(
                    updated.getResourceId(),
                    updated.getBatteryPercent(),
                    updated.getCurrentZoneId(),
                    updated.getLastUpdated()
            ));
        }

        return List.copyOf(events);
    }
}
