package com.urbanmove.identity.application.port.out;

import com.urbanmove.identity.domain.AccessToken;
import com.urbanmove.identity.domain.UserAccount;

public interface TokenIssuer {

    AccessToken issue(UserAccount account);
}
