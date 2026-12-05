package com.urbanmove.availability.application.port.in;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Quién hace la petición, ya autenticado por el adaptador de entrada. La aplicación solo decide qué
 * puede hacer; cómo se autentica (JWT u otro mecanismo) es cosa del adaptador.
 */
public record Requester(UUID userId, Set<Role> roles) {

    public Requester {
        Objects.requireNonNull(userId, "userId");
        roles = Set.copyOf(Objects.requireNonNull(roles, "roles"));
    }

    public boolean hasAny(Role... wanted) {
        for (Role role : wanted) {
            if (roles.contains(role)) {
                return true;
            }
        }
        return false;
    }
}
