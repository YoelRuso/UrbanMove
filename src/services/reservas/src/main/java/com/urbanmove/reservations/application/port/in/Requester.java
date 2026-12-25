package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.UserId;

import java.util.Objects;
import java.util.Set;

/**
 * Quién hace la petición, ya autenticado por el adaptador de entrada. La aplicación solo decide qué
 * puede hacer; cómo se autentica (JWT u otro mecanismo) es cosa del adaptador.
 */
public record Requester(UserId userId, Set<Role> roles) {

    public Requester {
        Objects.requireNonNull(userId, "userId");
        roles = Set.copyOf(Objects.requireNonNull(roles, "roles"));
    }

    public boolean has(Role role) {
        return roles.contains(role);
    }
}
