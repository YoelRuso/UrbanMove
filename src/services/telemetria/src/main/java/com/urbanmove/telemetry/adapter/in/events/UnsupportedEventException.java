package com.urbanmove.telemetry.adapter.in.events;

/**
 * El mensaje no se puede tratar: no es un sobre válido, le falta un dato o trae una versión de esquema que
 * este servicio no entiende. No se arregla reintentando, así que acaba en la DLQ
 * (docs/06-estandares/eventos.md).
 */
public class UnsupportedEventException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    UnsupportedEventException(String message) {
        super(message);
    }

    UnsupportedEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
