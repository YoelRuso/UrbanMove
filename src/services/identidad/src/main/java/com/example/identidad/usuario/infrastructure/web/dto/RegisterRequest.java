package com.example.identidad.usuario.infrastructure.web.dto;

import jakarta.validation.constraints.NotBlank;

/** El formato del correo y la política de contraseña los valida el dominio. */
public record RegisterRequest(@NotBlank String email, @NotBlank String password) {
}
