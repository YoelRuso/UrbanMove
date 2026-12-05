package com.urbanmove.rides.application;

/** El recurso con el que se quiere iniciar el viaje no existe en Disponibilidad (404). */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
