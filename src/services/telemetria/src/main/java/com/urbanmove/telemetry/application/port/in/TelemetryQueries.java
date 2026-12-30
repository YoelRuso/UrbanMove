package com.urbanmove.telemetry.application.port.in;

import com.urbanmove.telemetry.domain.model.Telemetry;

import java.util.UUID;

/** Puerto de entrada de las consultas. */
public interface TelemetryQueries {

    Telemetry get(UUID resourceId);

    PageResult<Telemetry> findLowBattery(PageQuery page);
}
