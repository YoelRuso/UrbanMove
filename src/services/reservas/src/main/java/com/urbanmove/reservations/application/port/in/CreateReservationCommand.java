package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.ResourceId;

import java.util.Objects;

/**
 * Datos de entrada para crear una reserva. El usuario sale siempre de {@link Requester}, nunca del cuerpo.
 * {@code idempotencyKey} es la cabecera {@code Idempotency-Key}: la misma clave del mismo usuario devuelve la
 * reserva que ya creó.
 */
public record CreateReservationCommand(Requester requester, ResourceId resourceId, String idempotencyKey) {

    public CreateReservationCommand {
        Objects.requireNonNull(requester, "requester");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    }
}
