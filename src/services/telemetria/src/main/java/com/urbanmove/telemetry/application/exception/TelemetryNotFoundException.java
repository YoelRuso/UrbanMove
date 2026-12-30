package com.urbanmove.telemetry.application.exception;

public class TelemetryNotFoundException extends RuntimeException {
    public TelemetryNotFoundException(String message) {
        super(message);
    }
}
