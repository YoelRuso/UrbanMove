package com.urbanmove.reservations.application.port.out;

import java.time.Instant;
import java.util.UUID;

/** Puerto de salida: eventos ya tratados, para descartar las entregas repetidas (ADR 0002). */
public interface ProcessedEvents {

    /** @return {@code false} si el evento ya estaba marcado */
    boolean markProcessed(UUID eventId, String eventType, Instant at);
}
