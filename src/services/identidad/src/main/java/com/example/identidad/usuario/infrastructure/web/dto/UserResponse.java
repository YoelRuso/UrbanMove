package com.example.identidad.usuario.infrastructure.web.dto;

import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.domain.model.UserAccount;
import com.example.identidad.usuario.domain.model.UserStatus;

import java.time.Instant;
import java.util.UUID;

/** Vista pública de una cuenta: nunca incluye el hash de la contraseña. */
public record UserResponse(UUID id, String email, Role role, UserStatus status, Instant createdAt) {

    public static UserResponse from(UserAccount account) {
        return new UserResponse(account.id(), account.email().value(), account.role(),
                account.status(), account.createdAt());
    }
}
