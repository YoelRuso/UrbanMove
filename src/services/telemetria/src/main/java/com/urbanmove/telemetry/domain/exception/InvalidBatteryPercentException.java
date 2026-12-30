package com.urbanmove.telemetry.domain.exception;

public class InvalidBatteryPercentException extends RuntimeException {
    public InvalidBatteryPercentException(int percent) {
        super("Invalid battery percentage: " + percent);
    }
}
