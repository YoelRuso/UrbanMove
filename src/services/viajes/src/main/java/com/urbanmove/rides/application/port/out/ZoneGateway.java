package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.ZoneId;

import java.util.Optional;

/** Puerto de salida hacia el Catálogo de zonas, para validar la zona de destino. Vacío si la zona no existe. */
public interface ZoneGateway {

    /** @throws com.urbanmove.rides.application.DependencyUnreachableException si Zonas no responde */
    Optional<ZoneInfo> find(ZoneId id);
}
