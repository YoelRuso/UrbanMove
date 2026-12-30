package com.urbanmove.identity.application;

import com.urbanmove.identity.application.port.in.SetUserRolesUseCase;
import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.domain.Role;
import com.urbanmove.identity.domain.UserNotFoundException;

import java.util.Set;
import java.util.UUID;

/** El cambio se nota en el siguiente token: uno ya emitido sigue valiendo hasta que caduca (ADR 0004). */
public class SetUserRolesService implements SetUserRolesUseCase {

    private final UserAccountRepository accounts;

    public SetUserRolesService(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public void setRoles(UUID userId, Set<Role> roles) {
        if (!accounts.update(userId, account -> account.withRoles(roles))) {
            throw new UserNotFoundException(userId);
        }
    }
}
