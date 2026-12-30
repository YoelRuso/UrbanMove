package com.urbanmove.telemetry.application.port.out;

import com.urbanmove.telemetry.application.port.in.PageQuery;
import com.urbanmove.telemetry.application.port.in.PageResult;
import com.urbanmove.telemetry.domain.model.Telemetry;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida de la telemetría guardada. */
public interface TelemetryRepository {

    Optional<Telemetry> findByResourceId(UUID resourceId);

    /** Recursos con la batería en el umbral o por debajo, de menor a mayor batería. */
    PageResult<Telemetry> findWithBatteryAtMost(int threshold, PageQuery page);

    /** Crea o actualiza. Falla si otro cambió el recurso desde que se leyó en la misma transacción. */
    void save(Telemetry telemetry);
}
