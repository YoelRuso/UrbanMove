package com.urbanmove.rides.application.port.in;

import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;

import java.util.Objects;
import java.util.Optional;

/** Iniciar un viaje, con reserva o solo con el recurso (§3.1). El usuario es siempre el que hace la petición. */
public record StartRideCommand(Requester requester, ResourceId resourceId, Optional<ReservationId> reservationId,
                               String idempotencyKey) {

    public StartRideCommand {
        Objects.requireNonNull(requester, "requester");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(reservationId, "reservationId");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
}
