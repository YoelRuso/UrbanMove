package com.urbanmove.identity.application.port.out;

import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.UserAccount;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: persistencia de cuentas. Lo implementa la capa de infraestructura. */
public interface UserAccountRepository {

    /**
     * Guarda la cuenta (alta o actualización).
     *
     * @throws com.urbanmove.identity.domain.EmailAlreadyRegisteredException
     *         si otro usuario ya tiene ese correo
     */
    UserAccount save(UserAccount account);

    Optional<UserAccount> findById(UUID id);

    Optional<UserAccount> findByEmail(EmailAddress email);

    boolean existsByEmail(EmailAddress email);
}
