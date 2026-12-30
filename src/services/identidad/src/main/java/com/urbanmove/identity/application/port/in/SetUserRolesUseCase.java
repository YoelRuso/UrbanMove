package com.urbanmove.identity.application.port.in;

import com.urbanmove.identity.domain.Role;

import java.util.Set;
import java.util.UUID;

public interface SetUserRolesUseCase {

    /**
     * Sustituye los roles de una cuenta.
     *
     * @throws com.urbanmove.identity.domain.UserNotFoundException       si la cuenta no existe
     * @throws com.urbanmove.identity.domain.RoleNotAssignableException si no queda ningún rol o se pide {@code SYSTEM}
     */
    void setRoles(UUID userId, Set<Role> roles);
}
