package com.example.identidad.usuario.domain.exception;

public class EmailAlreadyRegisteredException extends IdentidadException {

    public EmailAlreadyRegisteredException() {
        super("Ya existe una cuenta con ese correo");
    }
}
