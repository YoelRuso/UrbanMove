package com.urbanmove.identity.application.port.out;

import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.UserAccount;

import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Puerto de salida: persistencia de cuentas. Lo implementa la capa de infraestructura. */
public interface UserAccountRepository {

    /**
     * Guarda la cuenta (alta o actualización).
     *
     * @throws com.urbanmove.identity.domain.EmailAlreadyRegisteredException
     *         si otro usuario ya tiene ese correo
     */
    UserAccount save(UserAccount account);

    /**
     * Lee la cuenta, le aplica el cambio y la guarda sin que otra petición pueda cambiarla entre medias.
     *
     * @return {@code false} si la cuenta no existe
     */
    boolean update(UUID id, UnaryOperator<UserAccount> change);

    Optional<UserAccount> findById(UUID id);

    Optional<UserAccount> findByEmail(EmailAddress email);

    boolean existsByEmail(EmailAddress email);
}
