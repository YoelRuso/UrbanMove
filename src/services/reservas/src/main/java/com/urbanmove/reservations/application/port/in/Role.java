package com.urbanmove.reservations.application.port.in;

/** Roles de la propuesta de API (docs/02-servicios/apis-de-servicios-propuestas.md). */
public enum Role {
    USER,
    MAINTENANCE,
    ADMIN,
    /** Llamadas internas, como la de la Lambda de expiración. */
    SYSTEM
}
