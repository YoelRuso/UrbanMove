package com.example.identidad.usuario.application.port.in;

import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.domain.model.UserAccount;

public interface RegisterUserUseCase {

    UserAccount register(RegisterUserCommand command);

    record RegisterUserCommand(String email, String password, Role role) {
    }
}
