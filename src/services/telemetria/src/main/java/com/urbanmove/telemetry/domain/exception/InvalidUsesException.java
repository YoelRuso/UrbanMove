package com.urbanmove.telemetry.domain.exception;

public class InvalidUsesException extends RuntimeException {
    public InvalidUsesException(int uses) {
        super("Invalid uses: " + uses);
    }
}
