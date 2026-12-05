package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.ReservationId;

import java.util.Optional;

/** Puerto de salida hacia Reservas. Vacío si la reserva no existe. */
public interface ReservationGateway {

    /** @throws com.urbanmove.rides.application.DependencyUnreachableException si Reservas no responde */
    Optional<ReservationSnapshot> find(ReservationId id);
}
