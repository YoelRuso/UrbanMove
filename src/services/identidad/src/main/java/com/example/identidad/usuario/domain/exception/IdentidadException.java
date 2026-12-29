package com.example.identidad.usuario.domain.exception;

/** Base de los errores de negocio de Identidad. Ninguna depende de HTTP ni de un framework. */
public abstract class IdentidadException extends RuntimeException {

    protected IdentidadException(String message) {
        super(message);
    }
}
