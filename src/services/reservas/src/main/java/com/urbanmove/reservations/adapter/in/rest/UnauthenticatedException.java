package com.urbanmove.reservations.adapter.in.rest;

/** La petición no trae una identidad válida. */
class UnauthenticatedException extends RuntimeException {

    UnauthenticatedException(String message) {
        super(message);
    }
}
