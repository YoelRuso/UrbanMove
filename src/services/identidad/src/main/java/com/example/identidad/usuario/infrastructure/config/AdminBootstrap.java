package com.example.identidad.usuario.infrastructure.config;

import com.example.identidad.usuario.application.port.in.RegisterUserUseCase;
import com.example.identidad.usuario.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.example.identidad.usuario.domain.exception.EmailAlreadyRegisteredException;
import com.example.identidad.usuario.domain.model.Role;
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

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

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
            log.info("Administrador inicial creado");
        } catch (EmailAlreadyRegisteredException e) {
            log.info("El administrador inicial ya existe");
        }
    }
}
