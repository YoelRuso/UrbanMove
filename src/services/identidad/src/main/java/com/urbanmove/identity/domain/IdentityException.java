package com.urbanmove.identity.domain;

/** Base de los errores de negocio de Identidad. Ninguna depende de HTTP ni de un framework. */
public abstract class IdentityException extends RuntimeException {

    protected IdentityException(String message) {
        super(message);
    }
}
