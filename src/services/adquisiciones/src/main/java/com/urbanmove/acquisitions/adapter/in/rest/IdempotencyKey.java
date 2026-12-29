package com.urbanmove.acquisitions.adapter.in.rest;

import com.urbanmove.acquisitions.application.InvalidRequestException;

/** Cabecera {@code Idempotency-Key}, obligatoria en los POST que crean (docs/06-estandares/api.md). */
final class IdempotencyKey {

    static final String HEADER = "Idempotency-Key";
    static final int MAX_LENGTH = 200;

    private IdempotencyKey() {
    }

    static String validated(String key) {
        if (key.isBlank() || key.length() > MAX_LENGTH) {
            throw new InvalidRequestException("INVALID_IDEMPOTENCY_KEY",
                    HEADER + " must have between 1 and " + MAX_LENGTH + " characters");
        }
        return key;
    }
}
