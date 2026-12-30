package com.urbanmove.identity.domain;

public class InvalidEmailException extends IdentityException {

    public InvalidEmailException(String message) {
        super(message);
    }
}
