package com.urbanmove.inventory.application.port.in;

/** Roles acordados (docs/06-estandares/estandares-transversales.md). */
public enum Role {
    USER,
    MAINTENANCE,
    ADMIN,
    /** Llamadas internas entre servicios. */
    SYSTEM
}
