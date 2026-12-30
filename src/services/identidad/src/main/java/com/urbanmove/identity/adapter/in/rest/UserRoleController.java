package com.urbanmove.identity.adapter.in.rest;

import com.urbanmove.identity.application.port.in.SetUserRolesUseCase;
import com.urbanmove.identity.domain.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.UUID;

@RestController
class UserRoleController {

    private final SetUserRolesUseCase setUserRoles;

    UserRoleController(SetUserRolesUseCase setUserRoles) {
        this.setUserRoles = setUserRoles;
    }

    /** Solo administradores (lo exige {@code SecurityConfig}). */
    @PutMapping("/api/v1/users/{userId}/roles")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setRoles(@PathVariable UUID userId, @Valid @RequestBody SetRolesRequest request) {
        setUserRoles.setRoles(userId, request.roles());
    }

    record SetRolesRequest(@NotEmpty Set<@NotNull Role> roles) {
    }
}
