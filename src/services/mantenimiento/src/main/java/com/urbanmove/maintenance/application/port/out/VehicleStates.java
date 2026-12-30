package com.urbanmove.maintenance.application.port.out;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: el estado operativo de un recurso, que es de Disponibilidad (ADR 0005). */
public interface VehicleStates {

    /**
     * Estado de docs/01-arquitectura/estados-recurso.md, o vacío si Disponibilidad no conoce el recurso. Es texto
     * para que un estado nuevo no rompa este servicio.
     */
    Optional<String> stateOf(UUID resourceId);
}
