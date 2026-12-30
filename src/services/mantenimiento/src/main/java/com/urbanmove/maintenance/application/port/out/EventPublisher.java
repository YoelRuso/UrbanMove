package com.urbanmove.maintenance.application.port.out;

import com.urbanmove.maintenance.domain.DomainEvent;

/** Puerto de salida: publica un hecho de dominio en la misma transacción que el cambio que lo provoca. */
public interface EventPublisher {

    void publish(DomainEvent event);
}
