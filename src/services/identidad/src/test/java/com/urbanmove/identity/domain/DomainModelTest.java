package com.urbanmove.identity.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainModelTest {

    @Test
    void emailIsTrimmedAndLowercased() {
        assertThat(new EmailAddress("  Ana@Example.COM ").value()).isEqualTo("ana@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sin-arroba", "a@b", "a b@c.com", "@c.com"})
    void aMalformedEmailIsRejected(String invalid) {
        assertThatThrownBy(() -> new EmailAddress(invalid)).isInstanceOf(InvalidEmailException.class);
    }

    @Test
    void aNullEmailIsRejected() {
        assertThatThrownBy(() -> new EmailAddress(null)).isInstanceOf(InvalidEmailException.class);
    }

    @Test
    void aShortOrTooLongPasswordIsRejected() {
        assertThatThrownBy(() -> PasswordPolicy.validate("corta")).isInstanceOf(WeakPasswordException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate("x".repeat(73))).isInstanceOf(WeakPasswordException.class);
        assertThatThrownBy(() -> PasswordPolicy.validate(null)).isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void aValidPasswordIsAccepted() {
        PasswordPolicy.validate("una-clave-segura");
    }

    @Test
    void aNewAccountIsActiveAndSettingRolesReturnsACopy() {
        UserAccount account = UserAccount.register(new EmailAddress("a@b.com"), "hash", Role.USER, Instant.EPOCH);

        UserAccount promoted = account.withRoles(Set.of(Role.MAINTENANCE));

        assertThat(account.isActive()).isTrue();
        assertThat(account.roles()).containsExactly(Role.USER);
        assertThat(promoted.roles()).containsExactly(Role.MAINTENANCE);
        assertThat(promoted.id()).isEqualTo(account.id());
    }

    @Test
    void anAccountCannotLoseAllItsRolesNorGetTheSystemRole() {
        UserAccount account = UserAccount.register(new EmailAddress("a@b.com"), "hash", Role.USER, Instant.EPOCH);

        assertThatThrownBy(() -> account.withRoles(Set.of())).isInstanceOf(RoleNotAssignableException.class);
        assertThatThrownBy(() -> account.withRoles(Set.of(Role.ADMIN, Role.SYSTEM)))
                .isInstanceOf(RoleNotAssignableException.class);
    }

    @Test
    void theHashIsNotInTheTextRepresentation() {
        UserAccount account = UserAccount.register(new EmailAddress("a@b.com"), "secret-hash", Role.USER, Instant.EPOCH);

        assertThat(account.toString()).doesNotContain("secret-hash").doesNotContain("a@b.com");
    }
}
