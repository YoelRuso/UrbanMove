package com.urbanmove.reservations.config;

import com.urbanmove.reservations.FakeIdentity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.net.MalformedURLException;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cómo se guarda la clave pública de Identidad. */
class AuthConfigTest {

    private static final UUID USER = UUID.randomUUID();

    private final FakeIdentity identity = new FakeIdentity();
    private JwtDecoder decoder;

    @BeforeEach
    void createDecoder() throws MalformedURLException {
        decoder = new AuthConfig().jwtDecoder(identity.jwksUri(), FakeIdentity.ISSUER);
    }

    @AfterEach
    void stopIdentity() {
        identity.close();
    }

    private void accepts(String authorization) {
        assertThat(decoder.decode(token(authorization)).getSubject()).isEqualTo(USER.toString());
    }

    /**
     * Vale cualquier rechazo: {@code BadJwtException} (401) si la clave no existe, o {@code JwtException} (503)
     * si se ha agotado el límite de peticiones y no se puede comprobar.
     */
    private void rejects(String authorization) {
        assertThatThrownBy(() -> decoder.decode(token(authorization))).isInstanceOf(JwtException.class);
    }

    private static String token(String authorization) {
        return authorization.substring("Bearer ".length());
    }

    @Test
    void keepsTheLastKeyWhileIdentityIsDownEvenAfterItExpires() throws Exception {
        Duration ttl = Duration.ofMillis(300);
        decoder = AuthConfig.decoder(identity.jwksUri(), FakeIdentity.ISSUER, ttl, Duration.ofMillis(200));
        accepts(identity.bearer(USER, "USER"));
        identity.goDown();
        Thread.sleep(ttl.plusMillis(100));

        accepts(identity.bearer(USER, "USER"));
        // Se ha intentado renovar: la clave había caducado de verdad.
        assertThat(identity.requests()).isGreaterThan(1);
    }

    @Test
    void anUnknownKeyDoesNotDiscardTheGoodOneWhileIdentityIsDown() {
        accepts(identity.bearer(USER, "USER"));
        identity.goDown();

        rejects(FakeIdentity.signedWithUnknownKey(USER, "ADMIN"));
        accepts(identity.bearer(USER, "USER"));
    }

    @Test
    void acceptsANewKeyWithoutRestartingAndForgetsTheOldOne() {
        String signedWithOldKey = identity.bearer(USER, "USER");
        accepts(signedWithOldKey);
        identity.rotateKey();

        accepts(identity.bearer(USER, "USER"));
        rejects(signedWithOldKey);
    }

    @Test
    void forgedTokensDoNotFloodIdentity() {
        accepts(identity.bearer(USER, "USER"));

        for (int i = 0; i < 10; i++) {
            rejects(FakeIdentity.signedWithUnknownKey(USER, "ADMIN"));
        }

        assertThat(identity.requests()).isLessThanOrEqualTo(2);
        accepts(identity.bearer(USER, "USER"));
    }
}
