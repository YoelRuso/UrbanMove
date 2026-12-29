package com.example.identidad.usuario.application.port.in;

import com.example.identidad.usuario.domain.model.Role;
import com.example.identidad.usuario.domain.model.UserAccount;

import java.util.UUID;

public interface ChangeUserRoleUseCase {

    UserAccount changeRole(UUID userId, Role newRole);
}
