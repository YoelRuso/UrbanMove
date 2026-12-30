package com.urbanmove.identity.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Cuenta de acceso de un usuario. Solo contiene lo que Identidad posee: credenciales y roles.
 * Los datos personales y preferencias son de Perfiles de usuario.
 *
 * <p>Inmutable: los cambios devuelven una copia nueva.
 */
public record UserAccount(
        UUID id,
        EmailAddress email,
        String passwordHash,
        Set<Role> roles,
        UserStatus status,
        Instant createdAt) {

    public UserAccount {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(passwordHash, "passwordHash");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(createdAt, "createdAt");
        roles = Set.copyOf(Objects.requireNonNull(roles, "roles"));
        if (roles.isEmpty()) {
            throw new RoleNotAssignableException("An account needs at least one role");
        }
        if (roles.contains(Role.SYSTEM)) {
            throw new RoleNotAssignableException("Role SYSTEM is reserved for internal calls");
        }
    }

    /** Alta de una cuenta nueva: identificador nuevo, un solo rol y estado activo. */
    public static UserAccount register(EmailAddress email, String passwordHash, Role role, Instant now) {
        return new UserAccount(UUID.randomUUID(), email, passwordHash, Set.of(role), UserStatus.ACTIVE, now);
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public UserAccount withRoles(Set<Role> newRoles) {
        return new UserAccount(id, email, passwordHash, newRoles, status, createdAt);
    }

    /** Sin el hash de la contraseña, para que no acabe en un log por accidente. */
    @Override
    public String toString() {
        return "UserAccount[id=" + id + ", roles=" + roles + ", status=" + status + "]";
    }
}
