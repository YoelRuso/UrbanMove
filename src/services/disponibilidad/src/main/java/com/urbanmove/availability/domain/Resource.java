package com.urbanmove.availability.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Estado operativo de un recurso. Disponibilidad es su dueña y valida cada transición (ADR 0005).
 *
 * <p>Las transiciones están en docs/01-arquitectura/estados-recurso.md. Cada método devuelve {@code false} si el
 * evento se ignora en el estado actual y lanza {@link InvalidTransitionException} si no se permite.
 */
public final class Resource {

    /** Estados de los que solo se sale por Mantenimiento. */
    private static final Set<ResourceState> IN_WORKSHOP = Set.of(ResourceState.WITHDRAWN, ResourceState.CHARGING,
            ResourceState.REPAIRING, ResourceState.READY_FOR_SERVICE);

    private final ResourceId id;
    private final ResourceType type;
    private ZoneId zone;
    private ResourceState state;
    private final long version;
    private Instant updatedAt;
    private Instant lowBatteryAt;

    private Resource(ResourceId id, ResourceType type, ZoneId zone, ResourceState state, long version,
                     Instant updatedAt, Instant lowBatteryAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.state = Objects.requireNonNull(state, "state");
        this.version = version;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.lowBatteryAt = lowBatteryAt;
    }

    /** {@code VehiclePurchased}: (nuevo) a {@code AVAILABLE}, en su zona inicial. */
    public static Resource purchased(ResourceId id, ResourceType type, ZoneId initialZone, Instant now) {
        return new Resource(id, type, initialZone, ResourceState.AVAILABLE, 0, now, null);
    }

    /** Reconstruye un recurso guardado, sin validar transiciones. {@code lowBatteryAt} es nulo si nunca la tuvo baja. */
    public static Resource restore(ResourceId id, ResourceType type, ZoneId zone, ResourceState state, long version,
                                   Instant updatedAt, Instant lowBatteryAt) {
        return new Resource(id, type, zone, state, version, updatedAt, lowBatteryAt);
    }

    /** {@code VehicleReserved}: {@code AVAILABLE} a {@code RESERVED}. */
    public boolean reserve(Instant now) {
        return move(Set.of(ResourceState.AVAILABLE), ResourceState.RESERVED, "VehicleReserved", now);
    }

    /**
     * {@code ReservationCancelled} o {@code ReservationExpired}: {@code RESERVED} a {@code AVAILABLE}. Se ignora
     * si el recurso está en el taller: lo retiraron con la reserva activa y solo sale de allí con
     * {@code VehicleReturnedToService}.
     */
    public boolean releaseReservation(String event, Instant now) {
        return !IN_WORKSHOP.contains(state)
                && move(Set.of(ResourceState.RESERVED), ResourceState.AVAILABLE, event, now);
    }

    /** {@code RideStarted}: {@code RESERVED} o {@code AVAILABLE} (inicio sin reserva, §3.1) a {@code IN_USE}. */
    public boolean startRide(Instant now) {
        return move(Set.of(ResourceState.RESERVED, ResourceState.AVAILABLE), ResourceState.IN_USE, "RideStarted", now);
    }

    /** {@code RideFinished}: {@code IN_USE} a {@code AVAILABLE}, en la zona de destino. */
    public boolean finishRide(ZoneId destination, Instant now) {
        move(Set.of(ResourceState.IN_USE), ResourceState.AVAILABLE, "RideFinished", now);
        return moveTo(destination);
    }

    /**
     * {@code VehicleBatteryLow}: {@code AVAILABLE} a {@code LOW_BATTERY}. En {@code IN_USE} se rechaza para que se
     * reintente, porque el aviso ha adelantado al {@code RideFinished} que lo provocó. En los demás se ignora.
     *
     * <p>Un aviso más reciente en {@code LOW_BATTERY} solo actualiza la fecha: la orden anterior se ha cancelado,
     * aunque su cancelación no haya llegado todavía.
     */
    public boolean reportLowBattery(Instant occurredAt, Instant now) {
        boolean newer = state == ResourceState.LOW_BATTERY && isAfterLastWarning(occurredAt);
        if (!newer && state != ResourceState.AVAILABLE && state != ResourceState.IN_USE) {
            return false;
        }
        move(Set.of(ResourceState.AVAILABLE, ResourceState.LOW_BATTERY), ResourceState.LOW_BATTERY,
                "VehicleBatteryLow", now);
        lowBatteryAt = Objects.requireNonNull(occurredAt, "occurredAt");
        return true;
    }

    /**
     * {@code VehicleWithdrawnForMaintenance}: a {@code WITHDRAWN}. Se acepta también en {@code RESERVED}, porque
     * alguien puede reservarlo mientras lo retiran y el recurso ya no está en la calle.
     */
    public boolean withdraw(Instant now) {
        return move(Set.of(ResourceState.AVAILABLE, ResourceState.LOW_BATTERY, ResourceState.RESERVED),
                ResourceState.WITHDRAWN, "VehicleWithdrawnForMaintenance", now);
    }

    /** {@code MaintenanceTaskStarted}: a {@code CHARGING} si es una recarga y a {@code REPAIRING} si no. */
    public boolean startMaintenanceTask(MaintenanceTaskType type, Instant now) {
        ResourceState to = type == MaintenanceTaskType.RECHARGE ? ResourceState.CHARGING : ResourceState.REPAIRING;
        return move(Set.of(ResourceState.WITHDRAWN, ResourceState.READY_FOR_SERVICE), to, "MaintenanceTaskStarted",
                now);
    }

    /** {@code MaintenanceTaskFinished}: {@code CHARGING} o {@code REPAIRING} a {@code READY_FOR_SERVICE}. */
    public boolean finishMaintenanceTask(Instant now) {
        return move(Set.of(ResourceState.CHARGING, ResourceState.REPAIRING), ResourceState.READY_FOR_SERVICE,
                "MaintenanceTaskFinished", now);
    }

    /** {@code VehicleReturnedToService}: {@code READY_FOR_SERVICE} a {@code AVAILABLE}, en la zona donde lo dejan. */
    public boolean returnToService(ZoneId destination, Instant now) {
        move(Set.of(ResourceState.READY_FOR_SERVICE), ResourceState.AVAILABLE, "VehicleReturnedToService", now);
        return moveTo(destination);
    }

    /**
     * {@code MaintenanceOrderCancelled}: {@code LOW_BATTERY} a {@code AVAILABLE}. En los demás se ignora: una orden
     * por avería o por uso no cambia el estado hasta que se retira el recurso. También si es anterior al aviso de
     * batería: cancela otra orden y ha llegado tarde.
     */
    public boolean cancelMaintenance(Instant occurredAt, Instant now) {
        return state == ResourceState.LOW_BATTERY && isAfterLastWarning(occurredAt)
                && move(Set.of(ResourceState.LOW_BATTERY), ResourceState.AVAILABLE, "MaintenanceOrderCancelled", now);
    }

    /** {@code VehicleRelocated}: cambia de zona sin cambiar de estado. */
    public boolean relocate(ZoneId destination, Instant now) {
        move(Set.of(ResourceState.AVAILABLE, ResourceState.RESERVED, ResourceState.LOW_BATTERY), state,
                "VehicleRelocated", now);
        return moveTo(destination);
    }

    private boolean isAfterLastWarning(Instant occurredAt) {
        return lowBatteryAt == null || occurredAt.isAfter(lowBatteryAt);
    }

    private boolean move(Set<ResourceState> from, ResourceState to, String event, Instant now) {
        if (!from.contains(state)) {
            throw new InvalidTransitionException(id, state, event);
        }
        state = to;
        updatedAt = Objects.requireNonNull(now, "now");
        return true;
    }

    private boolean moveTo(ZoneId destination) {
        this.zone = Objects.requireNonNull(destination, "destination");
        return true;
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

    /** Cuándo ocurrió lo que provocó el último aviso de batería baja. */
    public Optional<Instant> lowBatteryAt() {
        return Optional.ofNullable(lowBatteryAt);
    }
}
