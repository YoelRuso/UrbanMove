package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;

import java.time.Instant;
import java.util.Objects;

/** Lo que Viajes necesita de una reserva de Reservas para iniciar un viaje con ella. */
public record ReservationSnapshot(UserId userId, ResourceId resourceId, ZoneId zone, ReservationState state,
                                  Instant expiresAt) {

    public ReservationSnapshot {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(expiresAt, "expiresAt");
    }

    /**
     * La reserva sigue reteniendo el recurso: {@code CONFIRMED}, o {@code CREATED} sin haber vencido. Una
     * {@code CREATED} vencida ya no vale aunque la Lambda de expiración aún no la haya marcado.
     */
    public boolean isActiveAt(Instant now) {
        return state == ReservationState.CONFIRMED
                || (state == ReservationState.CREATED && now.isBefore(expiresAt));
    }
}
