package com.example.identidad.usuario.application.service;

import com.example.identidad.usuario.application.port.in.RegisterUserUseCase;
import com.example.identidad.usuario.application.port.out.PasswordHasher;
import com.example.identidad.usuario.application.port.out.UserAccountRepository;
import com.example.identidad.usuario.domain.exception.EmailAlreadyRegisteredException;
import com.example.identidad.usuario.domain.model.EmailAddress;
import com.example.identidad.usuario.domain.model.PasswordPolicy;
import com.example.identidad.usuario.domain.model.UserAccount;

import java.time.Clock;

public class RegisterUserService implements RegisterUserUseCase {

    private final UserAccountRepository accounts;
    private final PasswordHasher hasher;
    private final Clock clock;

    public RegisterUserService(UserAccountRepository accounts, PasswordHasher hasher, Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Override
    public UserAccount register(RegisterUserCommand command) {
        EmailAddress email = new EmailAddress(command.email());
        PasswordPolicy.validate(command.password());
        if (accounts.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        UserAccount account = UserAccount.register(
                email, hasher.hash(command.password()), command.role(), clock.instant());
        // Si dos altas simultáneas pasan la comprobación, la restricción UNIQUE hace fallar la segunda
        // y el repositorio la traduce a EmailAlreadyRegisteredException.
        return accounts.save(account);
    }
}
