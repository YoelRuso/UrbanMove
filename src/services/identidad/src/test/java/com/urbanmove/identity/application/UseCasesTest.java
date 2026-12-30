package com.urbanmove.identity.application;

import com.urbanmove.identity.application.Fakes.FixedTokenIssuer;
import com.urbanmove.identity.application.Fakes.InMemoryAccounts;
import com.urbanmove.identity.application.Fakes.ReversingHasher;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.urbanmove.identity.application.AuthenticateUserService;
import com.urbanmove.identity.application.SetUserRolesService;
import com.urbanmove.identity.application.GetUserAccountService;
import com.urbanmove.identity.application.RegisterUserService;
import com.urbanmove.identity.domain.EmailAlreadyRegisteredException;
import com.urbanmove.identity.domain.InvalidCredentialsException;
import com.urbanmove.identity.domain.UserNotFoundException;
import com.urbanmove.identity.domain.WeakPasswordException;
import com.urbanmove.identity.domain.AccessToken;
import com.urbanmove.identity.domain.Role;
import com.urbanmove.identity.domain.UserAccount;
import com.urbanmove.identity.domain.UserRegistered;
import com.urbanmove.identity.domain.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UseCasesTest {

    private InMemoryAccounts accounts;
    private ReversingHasher hasher;
    private final List<UserRegistered> events = new ArrayList<>();
    private RegisterUserService register;
    private AuthenticateUserService authenticate;

    @BeforeEach
    void setUp() {
        accounts = new InMemoryAccounts();
        hasher = new ReversingHasher();
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
        register = new RegisterUserService(accounts, hasher, events::add, clock);
        authenticate = new AuthenticateUserService(accounts, hasher, new FixedTokenIssuer());
    }

    private UserAccount registerAna() {
        return register.register(new RegisterUserCommand("Ana@Example.com", "clave-segura-1", Role.USER));
    }

    // --- Registro ---

    @Test
    void registerStoresTheHashNeverThePassword() {
        UserAccount account = registerAna();

        assertThat(account.email().value()).isEqualTo("ana@example.com");
        assertThat(account.passwordHash()).isEqualTo("hash:clave-segura-1");
        assertThat(account.roles()).containsExactly(Role.USER);
        assertThat(account.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(accounts.store).containsKey(account.id());
        assertThat(events).extracting(UserRegistered::account).containsExactly(account);
    }

    @Test
    void registeringAnEmailTwiceFailsEvenWithOtherCase() {
        registerAna();

        assertThatThrownBy(() -> register.register(new RegisterUserCommand("ANA@example.com", "otra-clave-123", Role.USER)))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void aWeakPasswordIsRejectedAndNothingIsStoredOrPublished() {
        assertThatThrownBy(() -> register.register(new RegisterUserCommand("b@example.com", "corta", Role.USER)))
                .isInstanceOf(WeakPasswordException.class);
        assertThat(accounts.store).isEmpty();
        assertThat(events).isEmpty();
    }

    // --- Autenticación ---

    @Test
    void validCredentialsGetAToken() {
        UserAccount ana = registerAna();

        AccessToken token = authenticate.authenticate("ana@example.com", "clave-segura-1");

        assertThat(token.value()).isEqualTo("token-for-" + ana.id());
    }

    @Test
    void aWrongPasswordFails() {
        registerAna();

        assertThatThrownBy(() -> authenticate.authenticate("ana@example.com", "incorrecta-123"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void anUnknownOrMalformedEmailFailsWithTheSameError() {
        assertThatThrownBy(() -> authenticate.authenticate("nadie@example.com", "clave-segura-1"))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> authenticate.authenticate("no-es-un-correo", "clave-segura-1"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void aDisabledAccountCannotLogIn() {
        UserAccount ana = registerAna();
        accounts.store.put(ana.id(), new UserAccount(ana.id(), ana.email(), ana.passwordHash(),
                ana.roles(), UserStatus.DISABLED, ana.createdAt()));

        assertThatThrownBy(() -> authenticate.authenticate("ana@example.com", "clave-segura-1"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    // --- Consulta y cambio de rol ---

    @Test
    void settingRolesPersistsThem() {
        UserAccount ana = registerAna();

        new SetUserRolesService(accounts).setRoles(ana.id(), Set.of(Role.USER, Role.MAINTENANCE));

        assertThat(accounts.store.get(ana.id()).roles()).containsExactlyInAnyOrder(Role.USER, Role.MAINTENANCE);
    }

    @Test
    void settingRolesOfAnUnknownUserFails() {
        assertThatThrownBy(() -> new SetUserRolesService(accounts).setRoles(UUID.randomUUID(), Set.of(Role.ADMIN)))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void gettingAnUnknownUserFails() {
        assertThatThrownBy(() -> new GetUserAccountService(accounts).getById(UUID.randomUUID()))
                .isInstanceOf(UserNotFoundException.class);
    }
}
