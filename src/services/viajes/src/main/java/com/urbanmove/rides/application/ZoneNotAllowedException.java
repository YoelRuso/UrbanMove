package com.urbanmove.rides.application;

/** La zona de destino no existe o no se puede aparcar en ella (400 {@code ZONE_NOT_ALLOWED}). */
public class ZoneNotAllowedException extends RuntimeException {

    public ZoneNotAllowedException(String message) {
        super(message);
    }
}
