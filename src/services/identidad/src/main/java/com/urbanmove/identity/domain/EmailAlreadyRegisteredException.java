package com.urbanmove.identity.domain;

public class EmailAlreadyRegisteredException extends IdentityException {

    public EmailAlreadyRegisteredException() {
        super("An account with that email already exists");
    }
}
