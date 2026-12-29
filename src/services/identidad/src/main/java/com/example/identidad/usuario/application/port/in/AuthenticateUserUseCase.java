package com.example.identidad.usuario.application.port.in;

import com.example.identidad.usuario.domain.model.AccessToken;

public interface AuthenticateUserUseCase {

    /**
     * @throws com.example.identidad.usuario.domain.exception.InvalidCredentialsException
     *         si el correo no existe, la contraseña no coincide o la cuenta está deshabilitada
     */
    AccessToken authenticate(String email, String password);
}
