package com.example.identidad.usuario.infrastructure.security;

import com.example.identidad.usuario.application.port.out.TokenIssuer;
import com.example.identidad.usuario.domain.model.AccessToken;
import com.example.identidad.usuario.domain.model.UserAccount;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Emite JWT firmados con RS256. Claims: {@code sub} (id del usuario), {@code role},
 * {@code iss}, {@code iat}, {@code exp} y {@code jti}.
 */
@Component
public class JwtTokenIssuer implements TokenIssuer {

    public static final String ROLE_CLAIM = "role";

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final RSAKey signingKey;
    private final Clock clock;

    public JwtTokenIssuer(JwtEncoder encoder, JwtProperties properties, RSAKey signingKey, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.signingKey = signingKey;
        this.clock = clock;
    }

    @Override
    public AccessToken issue(UserAccount account) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.ttl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(account.id().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(ROLE_CLAIM, account.role().name())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(signingKey.getKeyID()).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, expiresAt);
    }
}
