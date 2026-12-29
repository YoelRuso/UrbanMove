package com.urbanmove.incidents.application;

import java.util.Objects;

/**
 * Error de negocio con el {@code code} que verá quien llama (docs/06-estandares/api.md). Cada subclase dice de
 * qué clase es el error; el adaptador REST decide con ella el estado HTTP.
 */
public abstract class CodedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    protected CodedException(String code, String message) {
        this(code, message, null);
    }

    protected CodedException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = Objects.requireNonNull(code, "code");
    }

    public String code() {
        return code;
    }
}
