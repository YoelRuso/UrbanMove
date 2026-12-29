package com.urbanmove.reservations.application;

/** La {@code Idempotency-Key} ya se usó para otra petición distinta (otro recurso) o a la vez. */
public class IdempotencyKeyConflictException extends RuntimeException {

    public IdempotencyKeyConflictException(String message) {
        super(message);
    }
}
