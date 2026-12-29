package com.example.identidad.usuario.application.port.out;

import com.example.identidad.usuario.domain.model.AccessToken;
import com.example.identidad.usuario.domain.model.UserAccount;

public interface TokenIssuer {

    AccessToken issue(UserAccount account);
}
