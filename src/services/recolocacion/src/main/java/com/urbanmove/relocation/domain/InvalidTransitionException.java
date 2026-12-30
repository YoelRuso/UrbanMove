package com.urbanmove.relocation.domain;

public class InvalidTransitionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    InvalidTransitionException(RelocationStatus from, RelocationStatus to) {
        super("Cannot change relocation order status from " + from + " to " + to);
    }
}
