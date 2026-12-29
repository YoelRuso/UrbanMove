package com.urbanmove.identity.config;

import com.urbanmove.identity.application.port.in.RegisterUserUseCase;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.urbanmove.identity.domain.EmailAlreadyRegisteredException;
import com.urbanmove.identity.domain.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Crea el primer administrador si se definen {@code IDENTIDAD_BOOTSTRAP_ADMIN_EMAIL} y
 * {@code IDENTIDAD_BOOTSTRAP_ADMIN_PASSWORD}. Sin ellas no hace nada: no hay credenciales por defecto.
 */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(AdminBootstrap.class);

    private final RegisterUserUseCase registerUser;
    private final String email;
    private final String password;

    AdminBootstrap(RegisterUserUseCase registerUser,
                   @Value("${identidad.bootstrap-admin.email:}") String email,
                   @Value("${identidad.bootstrap-admin.password:}") String password) {
        this.registerUser = registerUser;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        try {
            registerUser.register(new RegisterUserCommand(email, password, Role.ADMIN));
            LOG.info("Initial administrator created");
        } catch (EmailAlreadyRegisteredException e) {
            LOG.info("Initial administrator already exists");
        }
    }
}
