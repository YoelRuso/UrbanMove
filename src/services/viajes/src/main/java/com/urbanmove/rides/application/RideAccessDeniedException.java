package com.urbanmove.rides.application;

/** Quien pide no tiene permiso: rol que falta o viaje o reserva de otro usuario (403). */
public class RideAccessDeniedException extends RuntimeException {

    public RideAccessDeniedException(String message) {
        super(message);
    }
}
