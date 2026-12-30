package com.urbanmove.identity.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** Objeto de valor: un correo normalizado (sin espacios y en minúsculas). */
public record EmailAddress(String value) {

    private static final int MAX_LENGTH = 254;
    private static final Pattern FORMAT = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public EmailAddress {
        if (value == null) {
            throw new InvalidEmailException("Email is required");
        }
        value = value.trim().toLowerCase(Locale.ROOT);
        if (value.length() > MAX_LENGTH || !FORMAT.matcher(value).matches()) {
            throw new InvalidEmailException("Email is not valid");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
