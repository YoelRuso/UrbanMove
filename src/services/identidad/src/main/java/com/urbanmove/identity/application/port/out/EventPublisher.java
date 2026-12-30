package com.urbanmove.identity.application.port.out;

import com.urbanmove.identity.domain.UserRegistered;

/** Puerto de salida: publica un hecho de dominio en la misma transacción que el cambio que lo provoca. */
public interface EventPublisher {

    void publish(UserRegistered event);
}
