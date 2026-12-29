package com.example.identidad.usuario.application.service;

import com.example.identidad.usuario.application.port.in.ChangeUserRoleUseCase;
import com.example.identidad.usuario.application.port.out.UserAccountRepository;
import com.example.identidad.usuario.domain.exception.UserNotFoundException;
import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.domain.model.UserAccount;

import java.util.UUID;

public class ChangeUserRoleService implements ChangeUserRoleUseCase {

    private final UserAccountRepository accounts;

    public ChangeUserRoleService(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public UserAccount changeRole(UUID userId, Role newRole) {
        UserAccount account = accounts.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        return accounts.save(account.withRole(newRole));
    }
}
