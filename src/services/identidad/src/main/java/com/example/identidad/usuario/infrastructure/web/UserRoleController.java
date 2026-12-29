package com.example.identidad.usuario.infrastructure.web;

import com.example.identidad.usuario.application.port.in.ChangeUserRoleUseCase;
import com.example.identidad.usuario.infrastructure.web.dto.ChangeRoleRequest;
import com.example.identidad.usuario.infrastructure.web.dto.UserResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class UserRoleController {

    private final ChangeUserRoleUseCase changeUserRole;

    public UserRoleController(ChangeUserRoleUseCase changeUserRole) {
        this.changeUserRole = changeUserRole;
    }

    /** Solo administradores (lo exige {@code SecurityConfig}). */
    @PutMapping("/usuarios/{id}/rol")
    public UserResponse changeRole(@PathVariable UUID id, @Valid @RequestBody ChangeRoleRequest request) {
        return UserResponse.from(changeUserRole.changeRole(id, request.role()));
    }
}
