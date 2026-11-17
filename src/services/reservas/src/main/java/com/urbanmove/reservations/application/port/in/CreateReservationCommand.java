package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;

import java.util.Objects;

/** Datos de entrada para crear una reserva. */
public record CreateReservationCommand(UserId userId, ResourceId resourceId) {

    public CreateReservationCommand {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(resourceId, "resourceId");
    }
}
