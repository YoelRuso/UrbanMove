package com.urbanmove.acquisitions.application;

/** La petición choca con el estado actual. */
public class ConflictException extends CodedException {

    private static final long serialVersionUID = 1L;

    public ConflictException(String code, String message) {
        super(code, message);
    }
}
