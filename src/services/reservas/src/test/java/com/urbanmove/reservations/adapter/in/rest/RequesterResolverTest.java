package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.FakeIdentity;
import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.config.AuthConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.net.MalformedURLException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quién hace la petición: el JWT de Identidad y, solo si se activan, las cabeceras de desarrollo. */
class RequesterResolverTest {

    private static final UUID USER = UUID.randomUUID();

    private final FakeIdentity identity = new FakeIdentity();
    private RequesterResolver resolver;

    @BeforeEach
    void createResolver() throws MalformedURLException {
        resolver = resolver(false);
    }

    @AfterEach
    void stopIdentity() {
        identity.close();
    }

    private RequesterResolver resolver(boolean devHeaders) throws MalformedURLException {
        return new RequesterResolver(
                new AuthConfig().jwtDecoder(identity.jwksUri(), FakeIdentity.ISSUER), devHeaders);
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
        Requester requester = resolver.resolve(withToken(identity.bearer(USER, "USER", "MAINTENANCE")));

        assertThat(requester.userId().value()).isEqualTo(USER);
        assertThat(requester.roles()).containsExactlyInAnyOrder(Role.USER, Role.MAINTENANCE);
    }

    @Test
    void rejectsTokensThatIdentityDidNotIssueOrThatExpired() throws MalformedURLException {
        // Con las cabeceras de desarrollo activadas también: un token malo no se ignora.
        RequesterResolver withDevHeaders = resolver(true);

        for (String token : List.of(identity.expired(USER, "ADMIN"), identity.forged(USER, "ADMIN"),
                identity.fromOtherIssuer(USER, "ADMIN"), FakeIdentity.signedWithUnknownKey(USER, "ADMIN"),
                identity.bearer(USER, "BOSS"), identity.forSubject("not-a-uuid", "ADMIN"), "Bearer nonsense",
                "Bearer ")) {
            MockHttpServletRequest request = withDevHeaders(USER.toString(), "ADMIN");
            request.addHeader("Authorization", token);
            assertThatThrownBy(() -> withDevHeaders.resolve(request)).as(token)
                    .isInstanceOf(UnauthenticatedException.class);
        }
    }

    @Test
    void anUnreachableIdentityIsNotTheCallersFault() {
        identity.goDown();

        assertThatThrownBy(() -> resolver.resolve(withToken(identity.bearer(USER, "USER"))))
                .isInstanceOf(IdentityUnreachableException.class);
    }

    @Test
    void devHeadersOnlyWorkWhenEnabled() throws MalformedURLException {
        MockHttpServletRequest request = withDevHeaders(USER.toString(), "MAINTENANCE, ADMIN");

        assertThat(resolver(true).resolve(request).roles()).containsExactlyInAnyOrder(Role.MAINTENANCE, Role.ADMIN);
        assertThatThrownBy(() -> resolver.resolve(request)).isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    void rejectsInvalidDevHeaders() throws MalformedURLException {
        RequesterResolver withDevHeaders = resolver(true);

        for (MockHttpServletRequest request : List.of(withDevHeaders("not-a-uuid", "ADMIN"),
                withDevHeaders("", "ADMIN"), withDevHeaders(USER.toString(), "BOSS"))) {
            assertThatThrownBy(() -> withDevHeaders.resolve(request)).isInstanceOf(UnauthenticatedException.class);
        }
    }
}
