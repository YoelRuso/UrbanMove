package com.urbanmove.availability.application;

/** Quien pide la operación no tiene un rol que la permita. */
public class AccessDeniedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AccessDeniedException(String message) {
        super(message);
    }
}
