package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.domain.UserId;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Obtiene quién hace la petición.
 *
 * <p>PROVISIONAL hasta que el grupo decida la autenticación (decisión 7 de la propuesta de contratos).
 * Con {@code urbanmove.auth.dev-headers=true} se fía de las cabeceras {@code X-User-Id} y
 * {@code X-User-Roles} (roles separados por comas), lo que solo sirve en local: cualquiera puede
 * enviarlas. Con el valor por defecto, {@code false}, rechaza todas las peticiones con 401. Cuando se
 * decida, esta clase se sustituye por la validación del token sin tocar el controlador ni la aplicación.
 */
@Component
class RequesterResolver {

    static final String USER_HEADER = "X-User-Id";
    static final String ROLES_HEADER = "X-User-Roles";

    private final boolean trustHeaders;

    RequesterResolver(@Value("${urbanmove.auth.dev-headers:false}") boolean trustHeaders) {
        this.trustHeaders = trustHeaders;
    }

    Requester resolve(HttpServletRequest request) {
        if (!trustHeaders) {
            throw new UnauthenticatedException("Authentication is not configured");
        }
        String user = request.getHeader(USER_HEADER);
        String roles = request.getHeader(ROLES_HEADER);
        if (user == null || roles == null) {
            throw new UnauthenticatedException("Missing " + USER_HEADER + " or " + ROLES_HEADER);
        }
        try {
            Set<Role> parsed = Arrays.stream(roles.split(","))
                    .map(String::trim)
                    .filter(role -> !role.isEmpty())
                    .map(Role::valueOf)
                    .collect(Collectors.toUnmodifiableSet());
            return new Requester(new UserId(UUID.fromString(user.trim())), parsed);
        } catch (IllegalArgumentException e) {
            throw new UnauthenticatedException("Invalid " + USER_HEADER + " or " + ROLES_HEADER);
        }
    }
}
