package com.urbanmove.identity.domain;

import java.nio.charset.StandardCharsets;

/** Regla de negocio sobre contraseñas en claro, antes de aplicarles el hash. */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    /** BCrypt solo usa los primeros 72 bytes: se rechaza lo que se truncaría en silencio. */
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_LENGTH) {
            throw new WeakPasswordException("Password must have at least " + MIN_LENGTH + " characters");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new WeakPasswordException("Password must not exceed " + MAX_BYTES + " bytes");
        }
    }
}
