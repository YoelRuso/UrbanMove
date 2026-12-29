package com.urbanmove.acquisitions.adapter.in.rest;

/** No se ha podido obtener la clave pública de Identidad, así que no se puede validar ningún token. */
class IdentityUnreachableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    IdentityUnreachableException(Throwable cause) {
        super("Identity public key is not available", cause);
    }
}
