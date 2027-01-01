package com.urbanmove.reservations;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Identidad de mentira: firma tokens como los suyos y sirve la clave pública en un puerto libre. */
public final class FakeIdentity implements AutoCloseable {

    public static final String ISSUER = "urbanmove-identidad";

    private final HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();
    private volatile RSAKey key = newKey();
    private volatile boolean down;

    public FakeIdentity() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/.well-known/jwks.json", exchange -> {
            requests.incrementAndGet();
            byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(down ? 503 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    public String jwksUri() {
        return "http://localhost:" + server.getAddress().getPort() + "/.well-known/jwks.json";
    }

    /** Veces que se ha pedido la clave pública. */
    public int requests() {
        return requests.get();
    }

    public void goDown() {
        down = true;
    }

    /** Como al reiniciar Identidad con otra clave: los tokens nuevos se firman con ella. */
    public void rotateKey() {
        key = newKey();
    }

    /** Valor de {@code Authorization} válido para ese usuario y esos roles. */
    public String bearer(UUID user, String... roles) {
        return sign(key, user.toString(), ISSUER, Instant.now().plusSeconds(900), roles);
    }

    public String expired(UUID user, String... roles) {
        return sign(key, user.toString(), ISSUER, Instant.now().minusSeconds(900), roles);
    }

    public String fromOtherIssuer(UUID user, String... roles) {
        return sign(key, user.toString(), "someone-else", Instant.now().plusSeconds(900), roles);
    }

    public String forSubject(String subject, String... roles) {
        return sign(key, subject, ISSUER, Instant.now().plusSeconds(900), roles);
    }

    /** Dice estar firmado con la clave de Identidad, pero lo está con otra. */
    public String forged(UUID user, String... roles) {
        try {
            RSAKey other = new RSAKeyGenerator(2048).keyID(key.getKeyID()).generate();
            return sign(other, user.toString(), ISSUER, Instant.now().plusSeconds(900), roles);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Firmado con una clave que Identidad no publica. */
    public static String signedWithUnknownKey(UUID user, String... roles) {
        return sign(newKey(), user.toString(), ISSUER, Instant.now().plusSeconds(900), roles);
    }

    private static String sign(RSAKey key, String subject, String issuer, Instant expiresAt, String... roles) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                    new JWTClaimsSet.Builder().subject(subject).issuer(issuer)
                            .claim("roles", List.of(roles)).expirationTime(Date.from(expiresAt)).build());
            jwt.sign(new RSASSASigner(key));
            return "Bearer " + jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
