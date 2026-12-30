package com.urbanmove.telemetry.domain.exception;

public class InvalidDistanceException extends RuntimeException {
    public InvalidDistanceException(long distance) {
        super("Invalid distance: " + distance);
    }
}
