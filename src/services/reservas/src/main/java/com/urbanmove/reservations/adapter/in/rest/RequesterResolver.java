package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.domain.UserId;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Obtiene quién hace la petición a partir del JWT de Identidad (ADR 0004): {@code sub} es el usuario y
 * {@code roles}, sus roles.
 *
 * <p>Con {@code urbanmove.auth.dev-headers=true}, si no llega token acepta las cabeceras {@code X-User-Id} y
 * {@code X-Roles} (roles separados por comas). Es el perfil local acordado y solo sirve en local: cualquiera
 * puede enviarlas.
 */
@Component
class RequesterResolver {

    static final String USER_HEADER = "X-User-Id";
    static final String ROLES_HEADER = "X-Roles";
    static final String ROLES_CLAIM = "roles";
    private static final String BEARER = "Bearer ";

    private final JwtDecoder decoder;
    private final boolean trustHeaders;

    RequesterResolver(JwtDecoder decoder, @Value("${urbanmove.auth.dev-headers:false}") boolean trustHeaders) {
        this.decoder = decoder;
        this.trustHeaders = trustHeaders;
    }

    Requester resolve(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
            return fromToken(authorization.substring(BEARER.length()).trim());
        }
        String user = request.getHeader(USER_HEADER);
        String roles = request.getHeader(ROLES_HEADER);
        if (trustHeaders && user != null && roles != null) {
            return requester(user.trim(), List.of(roles.split(",")));
        }
        throw new UnauthenticatedException("Missing bearer token");
    }

    private Requester fromToken(String token) {
        Jwt jwt;
        try {
            jwt = decoder.decode(token);
        } catch (BadJwtException e) {
            throw new UnauthenticatedException("Invalid or expired token");
        } catch (JwtException e) {
            // No es culpa del token: no se ha podido leer la clave pública de Identidad.
            throw new IdentityUnreachableException(e);
        }
        Collection<String> roles = jwt.getClaimAsStringList(ROLES_CLAIM);
        return requester(jwt.getSubject(), roles == null ? List.of() : roles);
    }

    private static Requester requester(String user, Collection<String> roles) {
        try {
            return new Requester(new UserId(UUID.fromString(user)), roles.stream()
                    .map(String::trim)
                    .filter(role -> !role.isEmpty())
                    .map(Role::valueOf)
                    .collect(Collectors.toUnmodifiableSet()));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new UnauthenticatedException("Invalid user or roles");
        }
    }
}
