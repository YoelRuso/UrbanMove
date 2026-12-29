package com.urbanmove.incidents.domain;

public class InvalidTransitionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    InvalidTransitionException(String message) {
        super(message);
    }
}
