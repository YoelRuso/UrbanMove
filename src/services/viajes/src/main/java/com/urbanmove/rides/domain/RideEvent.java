package com.urbanmove.rides.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Evento de dominio de un viaje: {@code RideStarted} o {@code RideFinished}. Lleva el viaje tal como quedó;
 * el sobre común y el payload de cada evento los monta el adaptador del outbox
 * (docs/03-eventos/contratos-de-eventos.md).
 */
public record RideEvent(String type, Ride ride, Instant occurredAt) {

    /** Nombres del catálogo (§6) que publica Viajes. */
    public static final String RIDE_STARTED = "RideStarted";
    public static final String RIDE_FINISHED = "RideFinished";

    public RideEvent {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(ride, "ride");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }

    public static RideEvent started(Ride ride) {
        return new RideEvent(RIDE_STARTED, ride, ride.startedAt());
    }

    public static RideEvent finished(Ride ride) {
        return new RideEvent(RIDE_FINISHED, ride, ride.finishedAt().orElseThrow());
    }
}
