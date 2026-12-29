package com.urbanmove.identity.domain;

import java.time.Instant;

/** Token de acceso emitido tras autenticarse. Es opaco para el dominio. */
public record AccessToken(String value, Instant expiresAt) {
}
