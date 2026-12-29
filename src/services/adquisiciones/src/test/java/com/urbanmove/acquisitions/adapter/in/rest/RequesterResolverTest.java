package com.urbanmove.acquisitions.adapter.in.rest;

import com.urbanmove.acquisitions.TestTokens;
import com.urbanmove.acquisitions.application.port.in.Requester;
import com.urbanmove.acquisitions.application.port.in.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quién hace la petición: JWT de Identidad y, solo si se activa, las cabeceras de desarrollo. */
class RequesterResolverTest {

    private static final UUID USER = UUID.randomUUID();

    private static RequesterResolver resolver(String jwksUri, boolean devHeaders) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TestTokens.ISSUER));
        return new RequesterResolver(decoder, devHeaders);
    }

    private static MockHttpServletRequest withToken(String authorization) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", authorization);
        return request;
    }

    private static MockHttpServletRequest withDevHeaders(String user, String roles) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(RequesterResolver.USER_HEADER, user);
        request.addHeader(RequesterResolver.ROLES_HEADER, roles);
        return request;
    }

    @Test
    void readsUserAndRolesFromAValidToken() {
        Requester requester = resolver(TestTokens.jwksUri(), false)
                .resolve(withToken(TestTokens.bearer(USER, "USER", "MAINTENANCE")));

        assertThat(requester.userId().value()).isEqualTo(USER);
        assertThat(requester.roles()).containsExactlyInAnyOrder(Role.USER, Role.MAINTENANCE);
    }

    @Test
    void rejectsExpiredForgedAndForeignTokens() {
        RequesterResolver resolver = resolver(TestTokens.jwksUri(), true);

        for (String token : new String[] {TestTokens.expired(USER, "ADMIN"), TestTokens.forged(USER, "ADMIN"),
                TestTokens.fromOtherIssuer(USER, "ADMIN"), TestTokens.bearer(USER, "BOSS"), "Bearer nonsense"}) {
            assertThatThrownBy(() -> resolver.resolve(withToken(token))).isInstanceOf(UnauthenticatedException.class);
        }
    }

    @Test
    void anUnreachableIdentityIsNotTheCallersFault() {
        RequesterResolver resolver = resolver("http://localhost:1/jwks.json", false);

        assertThatThrownBy(() -> resolver.resolve(withToken(TestTokens.bearer(USER, "ADMIN"))))
                .isInstanceOf(IdentityUnreachableException.class);
    }

    @Test
    void devHeadersOnlyWorkWhenEnabled() {
        MockHttpServletRequest request = withDevHeaders(USER.toString(), "MAINTENANCE, ADMIN");

        assertThat(resolver(TestTokens.jwksUri(), true).resolve(request).roles())
                .containsExactlyInAnyOrder(Role.MAINTENANCE, Role.ADMIN);
        assertThatThrownBy(() -> resolver(TestTokens.jwksUri(), false).resolve(request))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", ""})
    void rejectsInvalidDevHeaders(String user) {
        assertThatThrownBy(() -> resolver(TestTokens.jwksUri(), true).resolve(withDevHeaders(user, "ADMIN")))
                .isInstanceOf(UnauthenticatedException.class);
    }
}
