package com.urbanmove.identity.domain;

import java.time.Instant;
import java.util.Objects;

/** Hecho de dominio: se ha creado una cuenta. Perfiles crea el perfil al recibirlo. */
public record UserRegistered(UserAccount account, Instant occurredAt) {

    public static final String EVENT_TYPE = "UserRegistered";

    public UserRegistered {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(occurredAt, "occurredAt");
    }
}
