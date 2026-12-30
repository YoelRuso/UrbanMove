package com.urbanmove.incidents.application.port.out;

import com.urbanmove.incidents.domain.DomainEvent;

/** Puerto de salida: publica un hecho de dominio en la misma transacción que el cambio que lo provoca. */
public interface EventPublisher {

    void publish(DomainEvent event);
}
