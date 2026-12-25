package com.urbanmove.availability.application.port.out;

import java.time.Instant;
import java.util.UUID;

/** Puerto de salida: registro de eventos ya tratados, para descartar repetidos (entrega al menos una vez). */
public interface ProcessedEvents {

    /**
     * Marca el evento como tratado en la misma transacción que el cambio de estado.
     *
     * @return {@code false} si ya estaba marcado
     */
    boolean markProcessed(UUID eventId, String eventType, Instant at);
}
