package com.urbanmove.acquisitions.application;

/** Quien hace la petición no tiene permiso. */
public class ForbiddenException extends CodedException {

    private static final long serialVersionUID = 1L;

    public ForbiddenException(String code, String message) {
        super(code, message);
    }
}
