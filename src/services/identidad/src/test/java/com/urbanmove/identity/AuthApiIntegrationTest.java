package com.urbanmove.identity;

import com.jayway.jsonpath.JsonPath;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase;
import com.urbanmove.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.urbanmove.identity.contract.Contracts;
import com.urbanmove.identity.domain.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Recorre la API completa (HTTP, casos de uso, JPA y outbox) contra PostgreSQL real y contra su contrato. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthApiIntegrationTest {

    private static final String PASSWORD = "safe-password-1";
    private static final String RESPONSES = "/paths/~1api~1v1~1auth~1%s/%s/responses/%s/content/application~1json/schema";

    @Autowired
    MockMvcTester mvc;
    @Autowired
    RegisterUserUseCase registerUser;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    JwtDecoder decoder;

    @BeforeEach
    void emptyOutbox() {
        jdbc.sql("DELETE FROM outbox").update();
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private static String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private MvcTestResult post(String path, String body) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String register(String email) {
        MvcTestResult result = post("/api/v1/auth/register", credentials(email, PASSWORD));
        assertThat(result).hasStatus(201);
        return JsonPath.read(body(result), "$.userId");
    }

    private String login(String email) {
        MvcTestResult result = post("/api/v1/auth/login", credentials(email, PASSWORD));
        assertThat(result).hasStatus(200);
        Contracts.assertMatchesApiPointer(RESPONSES.formatted("login", "post", "200"), body(result));
        return JsonPath.read(body(result), "$.accessToken");
    }

    private String adminToken() {
        String email = uniqueEmail();
        registerUser.register(new RegisterUserCommand(email, PASSWORD, Role.ADMIN));
        return login(email);
    }

    private MvcTestResult setRoles(String userId, String token, String roles) {
        return mvc.put().uri("/api/v1/users/{id}/roles", userId).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":" + roles + "}").exchange();
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
        Contracts.assertMatchesApiSchema("Problem", body(result));
    }

    @Test
    void registerLogInAndReadTheOwnAccount() {
        String email = uniqueEmail();
        MvcTestResult registered = post("/api/v1/auth/register", credentials(email, PASSWORD));
        assertThat(registered).hasStatus(201);
        Contracts.assertMatchesApiPointer(RESPONSES.formatted("register", "post", "201"), body(registered));
        assertThat(body(registered)).doesNotContain(PASSWORD);
        String userId = JsonPath.read(body(registered), "$.userId");

        Jwt token = decoder.decode(login(email));

        assertThat(token.getSubject()).isEqualTo(userId);
        assertThat(token.getClaimAsString("iss")).isEqualTo("urbanmove-identidad");
        assertThat(token.getClaimAsStringList("roles")).containsExactly("USER");
        assertThat(Duration.between(token.getIssuedAt(), token.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));

        MvcTestResult me = mvc.get().uri("/api/v1/auth/me").header("Authorization", "Bearer " + token.getTokenValue())
                .exchange();
        assertThat(me).hasStatus(200);
        Contracts.assertMatchesApiPointer(RESPONSES.formatted("me", "get", "200"), body(me));
        assertThat(me).bodyJson().extractingPath("$.email").isEqualTo(email);
    }

    @Test
    void registeringPublishesUserRegisteredWithTheCorrelationIdOfTheRequest() {
        String correlationId = UUID.randomUUID().toString();
        MvcTestResult result = mvc.post().uri("/api/v1/auth/register").header("X-Correlation-Id", correlationId)
                .contentType(MediaType.APPLICATION_JSON).content(credentials(uniqueEmail(), PASSWORD)).exchange();
        assertThat(result).hasStatus(201).hasHeader("X-Correlation-Id", correlationId);

        List<String> events = jdbc.sql("SELECT envelope::text FROM outbox").query(String.class).list();

        assertThat(events).hasSize(1);
        Contracts.assertValidEvent("UserRegistered", events.getFirst());
        assertThat((String) JsonPath.read(events.getFirst(), "$.correlationId")).isEqualTo(correlationId);
        assertThat((String) JsonPath.read(events.getFirst(), "$.payload.userId"))
                .isEqualTo(JsonPath.read(body(result), "$.userId"));
    }

    @Test
    void registeringTheSameEmailTwiceIsAConflictAndPublishesOnce() {
        String email = uniqueEmail();
        register(email);

        assertProblem(post("/api/v1/auth/register", credentials(email, PASSWORD)), 409, "EMAIL_ALREADY_REGISTERED");

        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void invalidInputIsABadRequest() {
        assertProblem(post("/api/v1/auth/register", credentials(uniqueEmail(), "short")), 400, "WEAK_PASSWORD");
        assertProblem(post("/api/v1/auth/register", credentials("not-an-email", PASSWORD)), 400, "INVALID_EMAIL");
        assertProblem(post("/api/v1/auth/register", "{}"), 400, "BAD_REQUEST");
    }

    @Test
    void aWrongPasswordAndAnUnknownEmailLookTheSame() {
        String email = uniqueEmail();
        register(email);

        assertProblem(post("/api/v1/auth/login", credentials(email, "wrong-password")), 401, "INVALID_CREDENTIALS");
        assertProblem(post("/api/v1/auth/login", credentials(uniqueEmail(), PASSWORD)), 401, "INVALID_CREDENTIALS");
    }

    @Test
    void aMissingOrTamperedTokenIsRejected() {
        assertProblem(mvc.get().uri("/api/v1/auth/me").exchange(), 401, "UNAUTHENTICATED");

        String email = uniqueEmail();
        register(email);
        String[] parts = login(email).split("\\.");
        String signature = parts[2];
        String tampered = parts[0] + "." + parts[1] + "." + (signature.charAt(0) == 'A' ? "B" : "A")
                + signature.substring(1);

        assertProblem(mvc.get().uri("/api/v1/auth/me").header("Authorization", "Bearer " + tampered).exchange(),
                401, "UNAUTHENTICATED");
    }

    @Test
    void anAdministratorGrantsRolesThatArriveInTheNextToken() {
        String admin = adminToken();
        String email = uniqueEmail();
        String userId = register(email);

        assertThat(setRoles(userId, admin, "[\"USER\",\"MAINTENANCE\"]")).hasStatus(204);
        assertThat(decoder.decode(login(email)).getClaimAsStringList("roles"))
                .containsExactly("MAINTENANCE", "USER");

        assertThat(setRoles(userId, admin, "[\"MAINTENANCE\"]")).hasStatus(204);
        assertThat(decoder.decode(login(email)).getClaimAsStringList("roles")).containsExactly("MAINTENANCE");
    }

    @Test
    void simultaneousRoleChangesDoNotAddUp() throws Exception {
        String admin = adminToken();
        String email = uniqueEmail();
        String userId = register(email);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 10; round++) {
                setRoles(userId, admin, "[\"USER\"]");
                List<Callable<Integer>> changes = List.of(
                        () -> setRoles(userId, admin, "[\"USER\",\"ADMIN\"]").getResponse().getStatus(),
                        () -> setRoles(userId, admin, "[\"USER\",\"MAINTENANCE\"]").getResponse().getStatus());
                for (Future<Integer> status : executor.invokeAll(changes)) {
                    assertThat(status.get()).isEqualTo(204);
                }
                assertThat(decoder.decode(login(email)).getClaimAsStringList("roles")).hasSize(2);
            }
        }
    }

    @Test
    void rolesAreProtected() {
        String email = uniqueEmail();
        String userId = register(email);
        String admin = adminToken();

        assertProblem(setRoles(userId, login(email), "[\"ADMIN\"]"), 403, "FORBIDDEN");
        assertProblem(setRoles(userId, admin, "[\"SYSTEM\"]"), 400, "ROLE_NOT_ASSIGNABLE");
        assertProblem(setRoles(userId, admin, "[]"), 400, "BAD_REQUEST");
        assertProblem(setRoles(userId, admin, "[\"BOSS\"]"), 400, "BAD_REQUEST");
        assertProblem(setRoles(UUID.randomUUID().toString(), admin, "[\"USER\"]"), 404, "USER_NOT_FOUND");
    }

    @Test
    void theJwksOnlyHasThePublicKey() {
        MvcTestResult result = mvc.get().uri("/.well-known/jwks.json").exchange();

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.keys[0].alg").isEqualTo("RS256");
        assertThat(body(result)).doesNotContain("\"d\"").doesNotContain("\"p\"").doesNotContain("\"q\"");
    }

    @Test
    void theAppsCanCallItFromTheBrowser() {
        assertThat(mvc.options().uri("/api/v1/auth/login").header("Origin", "http://localhost:5174")
                .header("Access-Control-Request-Method", "POST").exchange())
                .hasStatus(200).hasHeader("Access-Control-Allow-Origin", "http://localhost:5174");
        assertThat(mvc.options().uri("/api/v1/auth/login").header("Origin", "https://evil.example")
                .header("Access-Control-Request-Method", "POST").exchange()).hasStatus(403);
    }

    @Test
    void aCorrelationIdThatIsNotAUuidIsReplaced() {
        MvcTestResult result = mvc.get().uri("/actuator/health").header("X-Correlation-Id", "not a uuid").exchange();

        assertThat(result).hasStatus(200);
        assertThat(UUID.fromString(result.getResponse().getHeader("X-Correlation-Id"))).isNotNull();
    }
}
