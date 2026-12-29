package com.urbanmove.rides.application;

/** La {@code Idempotency-Key} ya se usó para otro recurso o la está usando otra petición (409). */
public class IdempotencyKeyConflictException extends RuntimeException {

    public IdempotencyKeyConflictException(String message) {
        super(message);
    }
}
