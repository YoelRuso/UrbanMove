package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.domain.ResourceId;

/** Puerto de salida: tomar y liberar un recurso en el servicio que decide si es reservable. */
public interface ResourceGateway {

    /** Devuelve {@code true} si el recurso se ha tomado para esta reserva. */
    boolean acquire(ResourceId resourceId);

    void release(ResourceId resourceId);
}
