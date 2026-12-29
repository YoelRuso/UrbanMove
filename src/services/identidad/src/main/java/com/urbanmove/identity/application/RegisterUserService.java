package com.urbanmove.identity.application;

import com.urbanmove.identity.application.port.in.RegisterUserUseCase;
import com.urbanmove.identity.application.port.out.EventPublisher;
import com.urbanmove.identity.application.port.out.PasswordHasher;
import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.EmailAlreadyRegisteredException;
import com.urbanmove.identity.domain.PasswordPolicy;
import com.urbanmove.identity.domain.UserAccount;
import com.urbanmove.identity.domain.UserRegistered;

import java.time.Clock;
import java.time.Instant;

/** Java puro: la transacción que une la cuenta y su evento la pone {@code config.UseCaseConfig}. */
public class RegisterUserService implements RegisterUserUseCase {

    private final UserAccountRepository accounts;
    private final PasswordHasher hasher;
    private final EventPublisher events;
    private final Clock clock;

    public RegisterUserService(UserAccountRepository accounts, PasswordHasher hasher, EventPublisher events,
                               Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public UserAccount register(RegisterUserCommand command) {
        EmailAddress email = new EmailAddress(command.email());
        PasswordPolicy.validate(command.password());
        if (accounts.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }
        Instant now = clock.instant();
        // Si dos altas simultáneas pasan la comprobación, la restricción UNIQUE hace fallar la segunda
        // y el repositorio la traduce a EmailAlreadyRegisteredException.
        UserAccount account = accounts.save(UserAccount.register(
                email, hasher.hash(command.password()), command.role(), now));
        events.publish(new UserRegistered(account, now));
        return account;
    }
}
