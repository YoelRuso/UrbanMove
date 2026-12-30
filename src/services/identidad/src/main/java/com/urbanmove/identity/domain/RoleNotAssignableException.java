package com.urbanmove.identity.domain;

public class RoleNotAssignableException extends IdentityException {

    private static final long serialVersionUID = 1L;

    public RoleNotAssignableException(String message) {
        super(message);
    }
}
