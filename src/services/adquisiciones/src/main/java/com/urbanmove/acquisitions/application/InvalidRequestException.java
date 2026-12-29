package com.urbanmove.acquisitions.application;

/** Los datos de la petición no son válidos. */
public class InvalidRequestException extends CodedException {

    private static final long serialVersionUID = 1L;

    public InvalidRequestException(String code, String message) {
        super(code, message);
    }
}
