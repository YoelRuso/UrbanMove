package com.urbanmove.availability.domain;

/** Estado operativo del recurso (docs/01-arquitectura/estados-recurso.md). Solo {@link #AVAILABLE} es reservable. */
public enum ResourceState {
    AVAILABLE,
    RESERVED,
    IN_USE,
    LOW_BATTERY,
    WITHDRAWN,
    CHARGING,
    REPAIRING,
    READY_FOR_SERVICE,
    RETIRED;

    public boolean isReservable() {
        return this == AVAILABLE;
    }
}
