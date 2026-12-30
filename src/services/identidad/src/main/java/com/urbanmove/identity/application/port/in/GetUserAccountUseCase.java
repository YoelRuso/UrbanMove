package com.urbanmove.identity.application.port.in;

import com.urbanmove.identity.domain.UserAccount;

import java.util.UUID;

public interface GetUserAccountUseCase {

    UserAccount getById(UUID id);
}
