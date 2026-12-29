package com.example.identidad.usuario.domain;

import com.example.identidad.usuario.domain.exception.InvalidEmailException;
import com.example.identidad.usuario.domain.exception.WeakPasswordException;
import com.example.identidad.usuario.domain.model.EmailAddress;
import com.example.identidad.usuario.domain.model.PasswordPolicy;
import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.domain.model.UserAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainModelTest {

    @Test
    void elCorreoSeNormalizaAMinusculasYSinEspacios() {
        assertThat(new EmailAddress("  Ana@Example.COM ").value()).isEqualTo("ana@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sin-arroba", "a@b", "a b@c.com", "@c.com"})
    void unCorreoMalFormadoSeRechaza(String invalid) {
        assertThatThrownBy(() -> new EmailAddress(invalid)).isInstanceOf(InvalidEmailException.class);
    }

    @Test
    void unCorreoNuloSeRechaza() {
        assertThatThrownBy(() -> new EmailAddress(null)).isInstanceOf(InvalidEmailException.class);
    }

    @Test
    void laContrasenaCorta0MuyLargaSeRechaza() {
        assertThatThrownBy(() -> PasswordPolicy.validate("corta")).isInstanceOf(WeakPasswordException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("x".repeat(73))).isInstanceOf(WeakPasswordException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate(null)).isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void unaContrasenaValidaSeAcepta() {
        PasswordPolicy.validate("una-clave-segura");
    }

    @Test
    void unaCuentaNuevaEstaActivaYCambiarElRolDevuelveUnaCopia() {
        UserAccount account = UserAccount.register(new EmailAddress("a@b.com"), "hash", Role.USER, Instant.EPOCH);

        UserAccount promoted = account.withRole(Role.MAINTENANCE);

        assertThat(account.isActive()).isTrue();
        assertThat(account.role()).isEqualTo(Role.USER);
        assertThat(promoted.role()).isEqualTo(Role.MAINTENANCE);
        assertThat(promoted.id()).isEqualTo(account.id());
    }
}
