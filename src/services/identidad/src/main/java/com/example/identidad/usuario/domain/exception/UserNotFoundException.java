package com.example.identidad.usuario.domain.exception;

import java.util.UUID;

public class UserNotFoundException extends IdentidadException {

    public UserNotFoundException(UUID id) {
        super("No existe el usuario " + id);
    }
}
