package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.RideEvent;

/** Puerto de salida: publica un evento de dominio. Se guarda en la misma transacción que el viaje. */
public interface EventPublisher {

    void publish(RideEvent event);
}
