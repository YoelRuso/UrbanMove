package com.urbanmove.identity.adapter.in.rest;

import com.urbanmove.identity.domain.AccessToken;

import java.time.Clock;
import java.time.Duration;

record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    /** {@code expiresIn} va en segundos, como en OAuth 2.0. */
    static TokenResponse from(AccessToken token, Clock clock) {
        long seconds = Math.max(0, Duration.between(clock.instant(), token.expiresAt()).getSeconds());
        return new TokenResponse(token.value(), "Bearer", seconds);
    }
}
