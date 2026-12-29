package com.example.identidad.usuario.application;

import com.example.identidad.usuario.application.Fakes.FixedTokenIssuer;
import com.example.identidad.usuario.application.Fakes.InMemoryAccounts;
import com.example.identidad.usuario.application.Fakes.ReversingHasher;
import com.example.identidad.usuario.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.example.identidad.usuario.application.service.AuthenticateUserService;
import com.example.identidad.usuario.application.service.ChangeUserRoleService;
import com.example.identidad.usuario.application.service.GetUserAccountService;
import com.example.identidad.usuario.application.service.RegisterUserService;
import com.example.identidad.usuario.domain.exception.EmailAlreadyRegisteredException;
import com.example.identidad.usuario.domain.exception.InvalidCredentialsException;
import com.example.identidad.usuario.domain.exception.UserNotFoundException;
import com.example.identidad.usuario.domain.exception.WeakPasswordException;
import com.example.identidad.usuario.domain.model.AccessToken;
import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.domain.model.UserAccount;
import com.example.identidad.usuario.domain.model.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UseCasesTest {

    private InMemoryAccounts accounts;
    private ReversingHasher hasher;
    private RegisterUserService register;
    private AuthenticateUserService authenticate;

    @BeforeEach
    void setUp() {
        accounts = new InMemoryAccounts();
        hasher = new ReversingHasher();
        Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
        register = new RegisterUserService(accounts, hasher, clock);
        authenticate = new AuthenticateUserService(accounts, hasher, new FixedTokenIssuer());
    }

    private UserAccount registerAna() {
        return register.register(new RegisterUserCommand("Ana@Example.com", "clave-segura-1", Role.USER));
    }

    // --- Registro ---

    @Test
    void registrarGuardaLaCuentaConHashYSinGuardarLaContrasenaEnClaro() {
        UserAccount account = registerAna();

        assertThat(account.email().value()).isEqualTo("ana@example.com");
        assertThat(account.passwordHash()).isEqualTo("hash:clave-segura-1");
        assertThat(account.role()).isEqualTo(Role.USER);
        assertThat(account.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(accounts.store).containsKey(account.id());
    }

    @Test
    void registrarUnCorreoYaUsadoFalla_aunqueCambieLaCapitalizacion() {
        registerAna();

        assertThatThrownBy(() -> register.register(new RegisterUserCommand("ANA@example.com", "otra-clave-123", Role.USER)))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void registrarConContrasenaDebilFallaYNoGuardaNada() {
        assertThatThrownBy(() -> register.register(new RegisterUserCommand("b@example.com", "corta", Role.USER)))
                .isInstanceOf(WeakPasswordException.class);
        assertThat(accounts.store).isEmpty();
    }

    // --- Autenticación ---

    @Test
    void conCredencialesCorrectasSeEmiteUnToken() {
        UserAccount ana = registerAna();

        AccessToken token = authenticate.authenticate("ana@example.com", "clave-segura-1");

        assertThat(token.value()).isEqualTo("token-de-" + ana.id());
    }

    @Test
    void conContrasenaIncorrectaFalla() {
        registerAna();

        assertThatThrownBy(() -> authenticate.authenticate("ana@example.com", "incorrecta-123"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void conCorreoInexistenteOMalFormadoFallaConElMismoError() {
        assertThatThrownBy(() -> authenticate.authenticate("nadie@example.com", "clave-segura-1"))
                .isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> authenticate.authenticate("no-es-un-correo", "clave-segura-1"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void unaCuentaDeshabilitadaNoPuedeAutenticarse() {
        UserAccount ana = registerAna();
        accounts.store.put(ana.id(), new UserAccount(ana.id(), ana.email(), ana.passwordHash(),
                ana.role(), UserStatus.DISABLED, ana.createdAt()));

        assertThatThrownBy(() -> authenticate.authenticate("ana@example.com", "clave-segura-1"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    // --- Consulta y cambio de rol ---

    @Test
    void cambiarElRolLoPersiste() {
        UserAccount ana = registerAna();

        UserAccount changed = new ChangeUserRoleService(accounts).changeRole(ana.id(), Role.MAINTENANCE);

        assertThat(changed.role()).isEqualTo(Role.MAINTENANCE);
        assertThat(accounts.store.get(ana.id()).role()).isEqualTo(Role.MAINTENANCE);
    }

    @Test
    void cambiarElRolDeUnUsuarioInexistenteFalla() {
        assertThatThrownBy(() -> new ChangeUserRoleService(accounts).changeRole(UUID.randomUUID(), Role.ADMIN))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void consultarUnUsuarioInexistenteFalla() {
        assertThatThrownBy(() -> new GetUserAccountService(accounts).getById(UUID.randomUUID()))
                .isInstanceOf(UserNotFoundException.class);
    }
}
