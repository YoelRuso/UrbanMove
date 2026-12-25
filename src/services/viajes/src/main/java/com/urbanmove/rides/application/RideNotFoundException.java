package com.urbanmove.rides.application;

/** El viaje no existe (404). */
public class RideNotFoundException extends RuntimeException {

    public RideNotFoundException(String message) {
        super(message);
    }
}
