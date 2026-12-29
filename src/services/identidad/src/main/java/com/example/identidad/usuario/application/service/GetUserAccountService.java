package com.example.identidad.usuario.application.service;

import com.example.identidad.usuario.application.port.in.GetUserAccountUseCase;
import com.example.identidad.usuario.application.port.out.UserAccountRepository;
import com.example.identidad.usuario.domain.exception.UserNotFoundException;
import com.example.identidad.usuario.domain.model.UserAccount;

import java.util.UUID;

public class GetUserAccountService implements GetUserAccountUseCase {

    private final UserAccountRepository accounts;

    public GetUserAccountService(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public UserAccount getById(UUID id) {
        return accounts.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
