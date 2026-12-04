package com.urbanmove.reservations.application.port.in;

/** Roles acordados (docs/06-estandares/estandares-transversales.md). */
public enum Role {
    USER,
    MAINTENANCE,
    ADMIN,
    /** Llamadas internas, como la de la Lambda de expiración. */
    SYSTEM
}
