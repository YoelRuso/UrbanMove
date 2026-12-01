package com.urbanmove.reservations.adapter.out.http;

import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.ResourceId;
import org.springframework.stereotype.Component;

/**
 * Adaptador de salida HTTP hacia el servicio de Disponibilidad.
 *
 * <p>PENDIENTE (ficha de Reservas, §7): contrato con Disponibilidad y su comportamiento ante fallo o
 * timeout (reintento, circuit breaker). Mientras no se decida, cualquier llamada falla de forma explícita.
 */
@Component
class AvailabilityClient implements ResourceGateway {

    @Override
    public boolean acquire(ResourceId resourceId) {
        throw new UnsupportedOperationException("PENDIENTE: contrato con Disponibilidad");
    }

    @Override
    public void release(ResourceId resourceId) {
        throw new UnsupportedOperationException("PENDIENTE: contrato con Disponibilidad");
    }
}
