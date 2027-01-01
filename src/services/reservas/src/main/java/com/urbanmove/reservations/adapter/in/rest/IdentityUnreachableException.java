package com.urbanmove.reservations.adapter.in.rest;

/** No se ha podido obtener la clave pública de Identidad, así que no se puede validar el token. */
class IdentityUnreachableException extends RuntimeException {

    IdentityUnreachableException(Throwable cause) {
        super("Identity public key is not available", cause);
    }
}
