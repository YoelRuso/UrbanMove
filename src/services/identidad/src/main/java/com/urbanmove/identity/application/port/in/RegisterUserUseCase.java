package com.urbanmove.identity.application.port.in;

import com.urbanmove.identity.domain.Role;
import com.urbanmove.identity.domain.UserAccount;

public interface RegisterUserUseCase {

    UserAccount register(RegisterUserCommand command);

    record RegisterUserCommand(String email, String password, Role role) {
    }
}
