package com.urbanmove.availability.application.port.in;

/** Qué ha pasado con un evento que se ha tratado sin error. */
public enum EventOutcome {
    /** Ha cambiado el recurso. */
    APPLIED,
    /** No afecta al recurso en su estado actual. No se vuelve a tratar. */
    IGNORED,
    /** Ya se había tratado ese {@code eventId}. */
    DUPLICATE
}
