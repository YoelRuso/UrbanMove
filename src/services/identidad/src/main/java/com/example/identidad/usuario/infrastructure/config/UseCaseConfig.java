package com.example.identidad.usuario.infrastructure.config;

import com.example.identidad.usuario.application.port.in.AuthenticateUserUseCase;
import com.example.identidad.usuario.application.port.in.ChangeUserRoleUseCase;
import com.example.identidad.usuario.application.port.in.GetUserAccountUseCase;
import com.example.identidad.usuario.application.port.in.RegisterUserUseCase;
import com.example.identidad.usuario.application.port.out.PasswordHasher;
import com.example.identidad.usuario.application.port.out.TokenIssuer;
import com.example.identidad.usuario.application.port.out.UserAccountRepository;
import com.example.identidad.usuario.application.service.AuthenticateUserService;
import com.example.identidad.usuario.application.service.ChangeUserRoleService;
import com.example.identidad.usuario.application.service.GetUserAccountService;
import com.example.identidad.usuario.application.service.RegisterUserService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Raíz de composición: aquí (y solo aquí) se conectan los casos de uso con sus adaptadores.
 * Así la capa de aplicación no depende de Spring.
 */
@Configuration
class UseCaseConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    RegisterUserUseCase registerUserUseCase(UserAccountRepository accounts, PasswordHasher hasher, Clock clock) {
        return new RegisterUserService(accounts, hasher, clock);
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
    ChangeUserRoleUseCase changeUserRoleUseCase(UserAccountRepository accounts) {
        return new ChangeUserRoleService(accounts);
    }
}
