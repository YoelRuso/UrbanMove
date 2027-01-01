package com.urbanmove.availability.config;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.net.MalformedURLException;
import java.net.URI;
import java.time.Duration;

/** Validación del JWT de Identidad (ADR 0004): firma RS256 con su clave pública, emisor y caducidad. */
@Configuration(proxyBeanMethods = false)
public class AuthConfig {

    private static final int CONNECT_TIMEOUT_MS = 1_000;
    private static final int READ_TIMEOUT_MS = 2_000;
    private static final Duration KEY_TTL = Duration.ofMinutes(5);
    private static final Duration MIN_REQUEST_INTERVAL = Duration.ofSeconds(30);

    @Bean
    public JwtDecoder jwtDecoder(@Value("${urbanmove.auth.jwks-uri}") String jwksUri,
                                 @Value("${urbanmove.auth.issuer}") String issuer) throws MalformedURLException {
        return decoder(jwksUri, issuer, KEY_TTL, MIN_REQUEST_INTERVAL);
    }

    /**
     * La clave pública se pide con el primer token y se renueva cada {@code keyTtl}. Si Identidad no responde se
     * sigue usando la última conocida, para que su caída no afecte a este servicio. Un token firmado con otra
     * clave hace que se pida de nuevo, así que se admite un cambio de clave sin reiniciar;
     * {@code minRequestInterval} limita las peticiones que puede provocar quien envía tokens falsos.
     *
     * <p>No se usa {@code NimbusJwtDecoder.withJwkSetUri}: con Identidad caída pierde la clave al caducar su
     * caché o al llegar un token con una clave desconocida, y entonces rechaza también los tokens válidos.
     */
    static JwtDecoder decoder(String jwksUri, String issuer, Duration keyTtl, Duration minRequestInterval)
            throws MalformedURLException {
        JWKSource<SecurityContext> keys = JWKSourceBuilder.<SecurityContext>create(URI.create(jwksUri).toURL(),
                        new DefaultResourceRetriever(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS,
                                JWKSourceBuilder.DEFAULT_HTTP_SIZE_LIMIT))
                .cache(keyTtl.toMillis(), JWKSourceBuilder.DEFAULT_CACHE_REFRESH_TIMEOUT)
                .refreshAheadCache(false)
                .rateLimited(minRequestInterval.toMillis())
                .outageTolerantForever()
                .build();
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(keys)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
        return decoder;
    }
}
