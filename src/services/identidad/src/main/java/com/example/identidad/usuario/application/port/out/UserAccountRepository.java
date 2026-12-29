package com.example.identidad.usuario.application.port.out;

import com.example.identidad.usuario.domain.model.EmailAddress;
import com.example.identidad.usuario.domain.model.UserAccount;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: persistencia de cuentas. Lo implementa la capa de infraestructura. */
public interface UserAccountRepository {

    /**
     * Guarda la cuenta (alta o actualización).
     *
     * @throws com.example.identidad.usuario.domain.exception.EmailAlreadyRegisteredException
     *         si otro usuario ya tiene ese correo
     */
    UserAccount save(UserAccount account);

    Optional<UserAccount> findById(UUID id);

    Optional<UserAccount> findByEmail(EmailAddress email);

    boolean existsByEmail(EmailAddress email);
}
