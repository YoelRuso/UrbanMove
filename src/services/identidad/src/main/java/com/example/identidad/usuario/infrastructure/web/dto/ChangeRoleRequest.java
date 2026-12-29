package com.example.identidad.usuario.infrastructure.web.dto;

import com.example.identidad.usuario.domain.model.Role;
import jakarta.validation.constraints.NotNull;

public record ChangeRoleRequest(@NotNull Role role) {
}
