package com.urbanmove.incidents.adapter.in.rest;

/** La petición no trae una identidad válida. */
class UnauthenticatedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    UnauthenticatedException(String message) {
        super(message);
    }

    UnauthenticatedException(String message, Throwable cause) {
        super(message, cause);
    }
}
