package com.example.identidad.usuario.infrastructure.persistence.repository;

import com.example.identidad.usuario.infrastructure.persistence.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Repositorio Spring Data. Solo lo usa el adaptador de persistencia, nunca el dominio. */
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
