package com.urbanmove.identity.adapter.in.rest;

import com.urbanmove.identity.domain.Role;
import com.urbanmove.identity.domain.UserAccount;

import java.util.List;
import java.util.UUID;

/** Vista pública de la propia cuenta: nunca incluye el hash de la contraseña. */
record UserResponse(UUID userId, String email, List<Role> roles) {

    static UserResponse from(UserAccount account) {
        return new UserResponse(account.id(), account.email().value(), account.roles().stream().sorted().toList());
    }
}
