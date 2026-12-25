package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.ResourceId;

import java.util.Optional;

/** Puerto de salida hacia Disponibilidad, para iniciar un viaje sin reserva. Vacío si el recurso no existe. */
public interface AvailabilityGateway {

    /** @throws com.urbanmove.rides.application.DependencyUnreachableException si Disponibilidad no responde */
    Optional<ResourceAvailability> availabilityOf(ResourceId resource);
}
