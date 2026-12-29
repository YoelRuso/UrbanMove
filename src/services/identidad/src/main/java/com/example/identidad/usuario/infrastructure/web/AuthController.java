package com.example.identidad.usuario.infrastructure.web;

import com.example.identidad.usuario.application.port.in.AuthenticateUserUseCase;
import com.example.identidad.usuario.application.port.in.GetUserAccountUseCase;
import com.example.identidad.usuario.application.port.in.RegisterUserUseCase;
import com.example.identidad.usuario.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.infrastructure.web.dto.LoginRequest;
import com.example.identidad.usuario.infrastructure.web.dto.RegisterRequest;
import com.example.identidad.usuario.infrastructure.web.dto.TokenResponse;
import com.example.identidad.usuario.infrastructure.web.dto.UserResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.UUID;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final RegisterUserUseCase registerUser;
    private final AuthenticateUserUseCase authenticateUser;
    private final GetUserAccountUseCase getUserAccount;
    private final Clock clock;

    public AuthController(RegisterUserUseCase registerUser, AuthenticateUserUseCase authenticateUser,
                          GetUserAccountUseCase getUserAccount, Clock clock) {
        this.registerUser = registerUser;
        this.authenticateUser = authenticateUser;
        this.getUserAccount = getUserAccount;
        this.clock = clock;
    }

    /** Registro público: siempre crea un usuario final. Los demás roles los concede un administrador. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(registerUser.register(
                new RegisterUserCommand(request.email(), request.password(), Role.USER)));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return TokenResponse.from(authenticateUser.authenticate(request.email(), request.password()), clock);
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(getUserAccount.getById(UUID.fromString(jwt.getSubject())));
    }
}
