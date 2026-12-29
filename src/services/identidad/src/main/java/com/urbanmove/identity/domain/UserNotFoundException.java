package com.urbanmove.identity.domain;

import java.util.UUID;

public class UserNotFoundException extends IdentityException {

    public UserNotFoundException(UUID id) {
        super("User " + id + " not found");
    }
}
