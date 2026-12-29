package com.example.identidad.usuario.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Cuenta de acceso de un usuario. Solo contiene lo que Identidad posee: credenciales y rol.
 * Los datos personales y preferencias son de Perfiles de usuario.
 *
 * <p>Inmutable: los cambios devuelven una copia nueva.
 */
public record UserAccount(
        UUID id,
        EmailAddress email,
        String passwordHash,
        Role role,
        UserStatus status,
        Instant createdAt) {

    public UserAccount {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(passwordHash, "passwordHash");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    /** Alta de una cuenta nueva: identificador nuevo y estado activo. */
    public static UserAccount register(EmailAddress email, String passwordHash, Role role, Instant now) {
        return new UserAccount(UUID.randomUUID(), email, passwordHash, role, UserStatus.ACTIVE, now);
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public UserAccount withRole(Role newRole) {
        return new UserAccount(id, email, passwordHash, newRole, status, createdAt);
    }
}
