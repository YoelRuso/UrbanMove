package com.urbanmove.identity.application.port.in;

import com.urbanmove.identity.domain.AccessToken;

public interface AuthenticateUserUseCase {

    /**
     * @throws com.urbanmove.identity.domain.InvalidCredentialsException
     *         si el correo no existe, la contraseña no coincide o la cuenta está deshabilitada
     */
    AccessToken authenticate(String email, String password);
}
