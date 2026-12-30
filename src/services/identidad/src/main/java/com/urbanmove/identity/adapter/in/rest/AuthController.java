package com.urbanmove.identity.adapter.in.rest;

import com.urbanmove.identity.application.port.in.AuthenticateUserUseCase;
import com.urbanmove.identity.application.port.in.GetUserAccountUseCase;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.urbanmove.identity.domain.Role;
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

/** Adaptador de entrada REST según src/contracts/api/identidad.openapi.yaml. */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private final RegisterUserUseCase registerUser;
    private final AuthenticateUserUseCase authenticateUser;
    private final GetUserAccountUseCase getUserAccount;
    private final Clock clock;

    AuthController(RegisterUserUseCase registerUser, AuthenticateUserUseCase authenticateUser,
                   GetUserAccountUseCase getUserAccount, Clock clock) {
        this.registerUser = registerUser;
        this.authenticateUser = authenticateUser;
        this.getUserAccount = getUserAccount;
        this.clock = clock;
    }

    /** Registro público: siempre crea un usuario final. Los demás roles los concede un administrador. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        return new RegisterResponse(registerUser.register(
                new RegisterUserCommand(request.email(), request.password(), Role.USER)).id());
    }

    @PostMapping("/login")
    TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return TokenResponse.from(authenticateUser.authenticate(request.email(), request.password()), clock);
    }

    @GetMapping("/me")
    UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(getUserAccount.getById(UUID.fromString(jwt.getSubject())));
    }

    record RegisterResponse(UUID userId) {
    }
}
