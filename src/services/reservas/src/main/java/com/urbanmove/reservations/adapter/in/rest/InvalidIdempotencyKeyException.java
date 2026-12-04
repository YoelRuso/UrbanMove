package com.urbanmove.reservations.adapter.in.rest;

/** La cabecera {@code Idempotency-Key} está vacía o es demasiado larga. */
class InvalidIdempotencyKeyException extends RuntimeException {

    InvalidIdempotencyKeyException(String message) {
        super(message);
    }
}
