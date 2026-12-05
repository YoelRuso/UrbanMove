package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.application.AvailabilityUnreachableException;
import com.urbanmove.reservations.domain.ResourceId;

import java.util.Optional;

/**
 * Puerto de salida: preguntar a Disponibilidad si un recurso es reservable. Disponibilidad no tiene
 * escrituras; se entera de las reservas por los eventos.
 */
public interface ResourceGateway {

    /**
     * Devuelve vacío si Disponibilidad no conoce el recurso.
     *
     * @throws AvailabilityUnreachableException si Disponibilidad no responde o responde con error
     */
    Optional<ResourceAvailability> availabilityOf(ResourceId resourceId);
}
