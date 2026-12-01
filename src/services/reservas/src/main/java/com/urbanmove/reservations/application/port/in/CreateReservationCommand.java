package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.ResourceId;

import java.util.Objects;

/** Datos de entrada para crear una reserva. El usuario sale siempre de {@link Requester}, nunca del cuerpo. */
public record CreateReservationCommand(Requester requester, ResourceId resourceId) {

    public CreateReservationCommand {
        Objects.requireNonNull(requester, "requester");
        Objects.requireNonNull(resourceId, "resourceId");
    }
}
