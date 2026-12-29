package com.urbanmove.acquisitions.application;

import java.util.Objects;

/**
 * Error de negocio con el {@code code} que verá quien llama (docs/06-estandares/api.md). Cada subclase dice de
 * qué clase es el error; el adaptador REST decide con ella el estado HTTP.
 */
public abstract class CodedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;

    protected CodedException(String code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
    }

    public String code() {
        return code;
    }
}
