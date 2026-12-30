package com.urbanmove.identity.adapter.out.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;
import java.util.UUID;

/** Repositorio Spring Data. Solo lo usa el adaptador de persistencia, nunca el dominio. */
interface UserRepository extends JpaRepository<User, UUID> {

    /** Los roles son filas aparte: sin bloquear al usuario, dos cambios simultáneos sumarían sus roles. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findLockedById(UUID id);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
