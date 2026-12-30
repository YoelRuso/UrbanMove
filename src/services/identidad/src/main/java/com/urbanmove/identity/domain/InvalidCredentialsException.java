package com.urbanmove.identity.domain;

/** Mensaje genérico a propósito: no revela si falló el correo o la contraseña. */
public class InvalidCredentialsException extends IdentityException {

    public InvalidCredentialsException() {
        super("Invalid credentials");
    }
}
