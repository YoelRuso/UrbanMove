package com.urbanmove.acquisitions.application.port.out;

import com.urbanmove.acquisitions.domain.DomainEvent;

/** Puerto de salida: publica un hecho de dominio en la misma transacción que el cambio que lo provoca. */
public interface EventPublisher {

    void publish(DomainEvent event);
}
