package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ResourceId;

import java.util.UUID;

/** Puerto de entrada de los eventos de Viajes. */
public interface RideEventHandler {

    /**
     * Pasa a {@code USED} la reserva con la que ha empezado un viaje.
     *
     * @return {@code false} si el evento ya se había tratado
     */
    boolean rideStarted(UUID eventId, ReservationId reservation, ResourceId resource);
}
