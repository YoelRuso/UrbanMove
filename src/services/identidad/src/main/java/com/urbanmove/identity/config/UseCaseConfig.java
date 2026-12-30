package com.urbanmove.identity.config;

import com.urbanmove.identity.application.port.in.AuthenticateUserUseCase;
import com.urbanmove.identity.application.port.in.SetUserRolesUseCase;
import com.urbanmove.identity.application.port.in.GetUserAccountUseCase;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase;
import com.urbanmove.identity.application.port.out.EventPublisher;
import com.urbanmove.identity.application.port.out.PasswordHasher;
import com.urbanmove.identity.application.port.out.TokenIssuer;
import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.application.AuthenticateUserService;
import com.urbanmove.identity.application.SetUserRolesService;
import com.urbanmove.identity.application.GetUserAccountService;
import com.urbanmove.identity.application.RegisterUserService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;

/**
 * Raíz de composición: aquí (y solo aquí) se conectan los casos de uso con sus adaptadores.
 * Así la capa de aplicación no depende de Spring.
 */
@Configuration
class UseCaseConfig {

    /** Precisión de microsegundos, la misma que {@code TIMESTAMPTZ} de PostgreSQL. */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    /** La cuenta y su evento en el outbox se guardan en la misma transacción: o los dos o ninguno. */
    @Bean
    RegisterUserUseCase registerUserUseCase(UserAccountRepository accounts, PasswordHasher hasher,
                                            EventPublisher events, Clock clock,
                                            PlatformTransactionManager txManager) {
        RegisterUserUseCase service = new RegisterUserService(accounts, hasher, events, clock);
        TransactionTemplate tx = new TransactionTemplate(txManager);
        return command -> tx.execute(status -> service.register(command));
    }

    @Bean
    AuthenticateUserUseCase authenticateUserUseCase(UserAccountRepository accounts, PasswordHasher hasher,
                                                    TokenIssuer tokenIssuer) {
        return new AuthenticateUserService(accounts, hasher, tokenIssuer);
    }

    @Bean
    GetUserAccountUseCase getUserAccountUseCase(UserAccountRepository accounts) {
        return new GetUserAccountService(accounts);
    }

    @Bean
    SetUserRolesUseCase setUserRolesUseCase(UserAccountRepository accounts,
                                            PlatformTransactionManager txManager) {
        SetUserRolesUseCase service = new SetUserRolesService(accounts);
        TransactionTemplate tx = new TransactionTemplate(txManager);
        return (userId, roles) -> tx.executeWithoutResult(status -> service.setRoles(userId, roles));
    }
}
