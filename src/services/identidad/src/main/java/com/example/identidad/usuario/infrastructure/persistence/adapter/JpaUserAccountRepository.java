package com.example.identidad.usuario.infrastructure.persistence.adapter;

import com.example.identidad.usuario.application.port.out.UserAccountRepository;
import com.example.identidad.usuario.domain.exception.EmailAlreadyRegisteredException;
import com.example.identidad.usuario.domain.model.EmailAddress;
import com.example.identidad.usuario.domain.model.UserAccount;
import com.example.identidad.usuario.infrastructure.persistence.entity.User;
import com.example.identidad.usuario.infrastructure.persistence.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Adaptador de salida: implementa el puerto del dominio con JPA y traduce entidad ↔ dominio. */
@Repository
@Transactional
public class JpaUserAccountRepository implements UserAccountRepository {

    private final UserRepository jpa;

    public JpaUserAccountRepository(UserRepository jpa) {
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
        return new User(a.id(), a.email().value(), a.passwordHash(), a.role(), a.status(), a.createdAt());
    }

    private UserAccount toDomain(User e) {
        return new UserAccount(
                e.getId(), new EmailAddress(e.getEmail()), e.getPasswordHash(),
                e.getRole(), e.getStatus(), e.getCreatedAt());
    }
}
