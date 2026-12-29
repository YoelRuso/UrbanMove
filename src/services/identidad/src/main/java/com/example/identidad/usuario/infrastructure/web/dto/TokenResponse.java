package com.example.identidad.usuario.infrastructure.web.dto;

import com.example.identidad.usuario.domain.model.AccessToken;

import java.time.Clock;
import java.time.Duration;

public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    /** {@code expiresIn} va en segundos, como en OAuth 2.0. */
    public static TokenResponse from(AccessToken token, Clock clock) {
        long seconds = Math.max(0, Duration.between(clock.instant(), token.expiresAt()).getSeconds());
        return new TokenResponse(token.value(), "Bearer", seconds);
    }
}
