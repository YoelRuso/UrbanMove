package com.urbanmove.identity.adapter.out.persistence;

import com.urbanmove.identity.application.port.out.UserAccountRepository;
import com.urbanmove.identity.domain.EmailAlreadyRegisteredException;
import com.urbanmove.identity.domain.EmailAddress;
import com.urbanmove.identity.domain.UserAccount;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Adaptador de salida: implementa el puerto del dominio con JPA y traduce entidad ↔ dominio. */
@Repository
@Transactional
class JpaUserAccountRepository implements UserAccountRepository {

    private final UserRepository jpa;

    JpaUserAccountRepository(UserRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public UserAccount save(UserAccount account) {
        try {
            return toDomain(jpa.saveAndFlush(toEntity(account)));
        } catch (DataIntegrityViolationException e) {
            // La restricción UNIQUE de email es la defensa definitiva frente a altas simultáneas.
            throw new EmailAlreadyRegisteredException();
        }
    }

    @Override
    public boolean update(UUID id, UnaryOperator<UserAccount> change) {
        Optional<User> locked = jpa.findLockedById(id);
        locked.ifPresent(user -> jpa.saveAndFlush(toEntity(change.apply(toDomain(user)))));
        return locked.isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccount> findById(UUID id) {
        return jpa.findById(id).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccount> findByEmail(EmailAddress email) {
        return jpa.findByEmail(email.value()).map(this::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByEmail(EmailAddress email) {
        return jpa.existsByEmail(email.value());
    }

    private User toEntity(UserAccount a) {
        return new User(a.id(), a.email().value(), a.passwordHash(), a.roles(), a.status(), a.createdAt());
    }

    private UserAccount toDomain(User e) {
        return new UserAccount(
                e.getId(), new EmailAddress(e.getEmail()), e.getPasswordHash(),
                e.getRoles(), e.getStatus(), e.getCreatedAt());
    }
}
