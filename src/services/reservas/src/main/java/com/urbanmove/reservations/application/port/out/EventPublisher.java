package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.domain.ReservationEvent;

/** Puerto de salida: publicar eventos de dominio. */
public interface EventPublisher {

    void publish(ReservationEvent event);
}
