package com.urbanmove.identity.application;

import com.urbanmove.identity.application.port.in.AuthenticateUserUseCase;
import com.urbanmove.identity.application.port.out.PasswordHasher;
import com.urbanmove.identity.application.port.out.TokenIssuer;
import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.domain.InvalidCredentialsException;
import com.urbanmove.identity.domain.InvalidEmailException;
import com.urbanmove.identity.domain.AccessToken;
import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.UserAccount;

import java.util.Optional;

public class AuthenticateUserService implements AuthenticateUserUseCase {

    private final UserAccountRepository accounts;
    private final PasswordHasher hasher;
    private final TokenIssuer tokenIssuer;
    /** Hash de relleno para tardar lo mismo cuando el correo no existe (evita enumerar usuarios por tiempo). */
    private final String fillerHash;

    public AuthenticateUserService(UserAccountRepository accounts, PasswordHasher hasher, TokenIssuer tokenIssuer) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.tokenIssuer = tokenIssuer;
        this.fillerHash = hasher.hash("filler-to-even-out-timing");
    }

    @Override
    public AccessToken authenticate(String email, String password) {
        Optional<UserAccount> found = findAccount(email);
        String hashToCheck = found.map(UserAccount::passwordHash).orElse(fillerHash);
        boolean passwordMatches = password != null && hasher.matches(password, hashToCheck);

        UserAccount account = found
                .filter(a -> passwordMatches && a.isActive())
                .orElseThrow(InvalidCredentialsException::new);
        return tokenIssuer.issue(account);
    }

    private Optional<UserAccount> findAccount(String email) {
        try {
            return accounts.findByEmail(new EmailAddress(email));
        } catch (InvalidEmailException e) {
            return Optional.empty();
        }
    }
}
