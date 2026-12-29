package com.urbanmove.acquisitions.application;

/** Lo que se pide no existe. */
public class NotFoundException extends CodedException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String code, String message) {
        super(code, message);
    }
}
