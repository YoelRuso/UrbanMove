package com.example.identidad.usuario.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configuración de los tokens ({@code identidad.jwt.*}).
 *
 * @param issuer     valor del claim {@code iss}
 * @param ttl        vida del token de acceso
 * @param privateKey clave privada RSA en PEM (PKCS#8). Si está vacía se genera una clave
 *                   temporal al arrancar: solo válido en desarrollo, los tokens mueren al reiniciar.
 */
@ConfigurationProperties(prefix = "identidad.jwt")
public record JwtProperties(String issuer, Duration ttl, String privateKey) {

    public JwtProperties {
        if (issuer == null || issuer.isBlank()) {
            issuer = "urbanmove-identidad";
        }
        if (ttl == null) {
            ttl = Duration.ofMinutes(15);
        }
    }
}
