package com.urbanmove.availability.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * Estado operativo de un recurso. Disponibilidad es su dueña y valida cada transición (ADR 0005).
 *
 * <p>Implementa solo las transiciones del primer corte (docs/01-arquitectura/estado-y-reservas.md). Las de
 * batería y mantenimiento siguen abiertas en estados-recurso.md y no se aceptan todavía.
 */
public final class Resource {

    private final ResourceId id;
    private final ResourceType type;
    private ZoneId zone;
    private ResourceState state;
    private final long version;
    private Instant updatedAt;

    private Resource(ResourceId id, ResourceType type, ZoneId zone, ResourceState state, long version,
                     Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.state = Objects.requireNonNull(state, "state");
        this.version = version;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /** {@code VehiclePurchased}: (nuevo) a {@code AVAILABLE}, en su zona inicial. */
    public static Resource purchased(ResourceId id, ResourceType type, ZoneId initialZone, Instant now) {
        return new Resource(id, type, initialZone, ResourceState.AVAILABLE, 0, now);
    }

    /** Reconstruye un recurso guardado, sin validar transiciones. */
    public static Resource restore(ResourceId id, ResourceType type, ZoneId zone, ResourceState state, long version,
                                   Instant updatedAt) {
        return new Resource(id, type, zone, state, version, updatedAt);
    }

    /** {@code VehicleReserved}: {@code AVAILABLE} a {@code RESERVED}. */
    public void reserve(Instant now) {
        move(Set.of(ResourceState.AVAILABLE), ResourceState.RESERVED, "VehicleReserved", now);
    }

    /** {@code ReservationCancelled} o {@code ReservationExpired}: {@code RESERVED} a {@code AVAILABLE}. */
    public void releaseReservation(String event, Instant now) {
        move(Set.of(ResourceState.RESERVED), ResourceState.AVAILABLE, event, now);
    }

    /** {@code RideStarted}: {@code RESERVED} o {@code AVAILABLE} (inicio sin reserva, §3.1) a {@code IN_USE}. */
    public void startRide(Instant now) {
        move(Set.of(ResourceState.RESERVED, ResourceState.AVAILABLE), ResourceState.IN_USE, "RideStarted", now);
    }

    /** {@code RideFinished}: {@code IN_USE} a {@code AVAILABLE}, en la zona de destino. */
    public void finishRide(ZoneId destination, Instant now) {
        move(Set.of(ResourceState.IN_USE), ResourceState.AVAILABLE, "RideFinished", now);
        this.zone = Objects.requireNonNull(destination, "destination");
    }

    private void move(Set<ResourceState> from, ResourceState to, String event, Instant now) {
        if (!from.contains(state)) {
            throw new InvalidTransitionException(id, state, event);
        }
        state = to;
        updatedAt = Objects.requireNonNull(now, "now");
    }

    public boolean isReservable() {
        return state.isReservable();
    }

    public ResourceId id() {
        return id;
    }

    public ResourceType type() {
        return type;
    }

    public ZoneId zone() {
        return zone;
    }

    public ResourceState state() {
        return state;
    }

    /** Versión con la que se leyó. El repositorio solo guarda si nadie la ha cambiado entretanto. */
    public long version() {
        return version;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
