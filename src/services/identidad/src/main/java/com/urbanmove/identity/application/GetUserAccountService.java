package com.urbanmove.identity.application;

import com.urbanmove.identity.application.port.in.GetUserAccountUseCase;
import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.domain.UserNotFoundException;
import com.urbanmove.identity.domain.UserAccount;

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
