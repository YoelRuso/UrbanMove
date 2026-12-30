package com.urbanmove.identity.adapter.in.rest;

import jakarta.validation.constraints.NotBlank;

/** El formato del correo y la política de contraseña los valida el dominio. */
record RegisterRequest(@NotBlank String email, @NotBlank String password) {
}
