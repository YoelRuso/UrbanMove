package com.urbanmove.identity.domain;

/** Roles acordados (docs/06-estandares/estandares-transversales.md). */
public enum Role {
    USER,
    MAINTENANCE,
    ADMIN,
    /** Llamadas internas entre servicios y Lambdas. Ninguna cuenta de persona puede tenerlo. */
    SYSTEM
}
