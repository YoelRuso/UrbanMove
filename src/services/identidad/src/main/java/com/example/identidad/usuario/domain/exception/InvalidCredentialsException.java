package com.example.identidad.usuario.domain.exception;

/** Mensaje genérico a propósito: no revela si falló el correo o la contraseña. */
public class InvalidCredentialsException extends IdentidadException {

    public InvalidCredentialsException() {
        super("Credenciales inválidas");
    }
}
