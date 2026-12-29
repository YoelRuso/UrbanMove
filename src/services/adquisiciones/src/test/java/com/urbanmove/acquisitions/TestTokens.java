package com.urbanmove.acquisitions;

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
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Identidad de mentira: firma tokens como los suyos y sirve la clave pública en un puerto libre. */
public final class TestTokens {

    public static final String ISSUER = "urbanmove-identidad";
    private static final RSAKey KEY = generate();
    private static final HttpServer SERVER = serve();

    private TestTokens() {
    }

    public static String jwksUri() {
        return "http://localhost:" + SERVER.getAddress().getPort() + "/.well-known/jwks.json";
    }

    /** Cabecera {@code Authorization} válida para ese usuario y esos roles. */
    public static String bearer(UUID user, String... roles) {
        return "Bearer " + sign(KEY, user, ISSUER, Instant.now().plusSeconds(900), roles);
    }

    public static String expired(UUID user, String... roles) {
        return "Bearer " + sign(KEY, user, ISSUER, Instant.now().minusSeconds(900), roles);
    }

    public static String fromOtherIssuer(UUID user, String... roles) {
        return "Bearer " + sign(KEY, user, "someone-else", Instant.now().plusSeconds(900), roles);
    }

    /** Firmado con otra clave, aunque diga ser la de Identidad. */
    public static String forged(UUID user, String... roles) {
        return "Bearer " + sign(generate(), user, ISSUER, Instant.now().plusSeconds(900), roles);
    }

    private static String sign(RSAKey key, UUID user, String issuer, Instant expiresAt, String... roles) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test").build(),
                    new JWTClaimsSet.Builder().subject(user.toString()).issuer(issuer)
                            .claim("roles", List.of(roles)).expirationTime(Date.from(expiresAt)).build());
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RSAKey generate() {
        try {
            return new RSAKeyGenerator(2048).keyID("test").generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static HttpServer serve() {
        try {
            byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
