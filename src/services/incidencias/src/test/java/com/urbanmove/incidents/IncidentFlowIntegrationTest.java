package com.urbanmove.incidents;

import com.jayway.jsonpath.JsonPath;
import com.urbanmove.incidents.contract.Contracts;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Del JWT al outbox, con PostgreSQL real y los contratos compartidos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class IncidentFlowIntegrationTest {

    private static final FakeIdentity IDENTITY = new FakeIdentity();
    private static final String PATH = "/api/v1/incidents";
    private static final UUID USER = UUID.randomUUID();
    private static final UUID WORKER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID RESOURCE = UUID.randomUUID();

    @Autowired
    MockMvcTester mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MeterRegistry registry;
    @Autowired
    PlatformTransactionManager txManager;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry registry) {
        registry.add("urbanmove.auth.jwks-uri", IDENTITY::jwksUri);
    }

    @BeforeEach
    void clean() {
        jdbc.sql("TRUNCATE incident, idempotency_key, outbox").update();
    }

    @AfterEach
    void validateEvents() {
        assertThat(outbox()).allSatisfy(event -> {
            Contracts.assertValidEvent("IncidentReported", event);
            Map<String, Object> payload = JsonPath.read(event, "$.payload");
            assertThat(payload).containsOnlyKeys("incidentId", "resourceId", "type");
        });
    }

    private List<String> outbox() {
        return jdbc.sql("SELECT envelope::text FROM outbox").query(String.class).list();
    }

    private double reported() {
        return registry.get("incidents_reported_total").tag("service", "incidencias").counter().count();
    }

    private static String user() {
        return IDENTITY.bearer(USER, "USER");
    }

    private static String worker() {
        return IDENTITY.bearer(WORKER, "MAINTENANCE");
    }

    private static String admin() {
        return IDENTITY.bearer(ADMIN, "ADMIN");
    }

    private static String request(UUID resource, String description) {
        return """
                {"resourceId":"%s","type":"BREAKDOWN","description":"%s"}
                """.formatted(resource, description);
    }

    private MvcTestResult post(String body, String key, String authorization) {
        var request = mvc.post().uri(PATH).contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return (authorization == null ? request : request.header("Authorization", authorization)).exchange();
    }

    private MvcTestResult resolve(String id, String resolution, String authorization) {
        return mvc.post().uri(PATH + "/" + id + "/resolve").header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON).content("{\"resolution\":\"" + resolution + "\"}").exchange();
    }

    private MvcTestResult get(String path, String authorization) {
        return mvc.get().uri(path).header("Authorization", authorization).exchange();
    }

    private static String checked(MvcTestResult result, int status, String schema) {
        assertThat(result).hasStatus(status);
        try {
            String body = result.getResponse().getContentAsString();
            Contracts.assertMatchesApiSchema(schema, body);
            return body;
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        String body = checked(result, status, "Problem");
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(JsonPath.<String>read(body, "$.code")).isEqualTo(code);
    }

    private String report(UUID resource, String key, String authorization) {
        MvcTestResult result = post(request(resource, "Broken lock"), key, authorization);
        String body = checked(result, 201, "Incident");
        String id = JsonPath.read(body, "$.id");
        assertThat(result.getResponse().getHeader("Location")).endsWith(PATH + "/" + id);
        return body;
    }

    private void assertPage(String query, String authorization, int total, String... ids) {
        String body = checked(get(PATH + query, authorization), 200, "IncidentPage");
        assertThat(JsonPath.<Integer>read(body, "$.total")).isEqualTo(total);
        assertThat(JsonPath.<List<String>>read(body, "$.items[*].id")).containsExactly(ids);
    }

    @Test
    void reportsAndResolvesOnceWithoutDisclosingTheDescription() {
        double before = reported();
        String created = report(RESOURCE, "k", user());
        String id = JsonPath.read(created, "$.id");
        assertThat(JsonPath.<String>read(created, "$.reportedBy")).isEqualTo(USER.toString());
        assertThat(JsonPath.<String>read(created, "$.status")).isEqualTo("REPORTED");
        assertThat(JsonPath.<Object>read(created, "$.resolvedBy")).isNull();
        assertThat(JsonPath.<Object>read(created, "$.resolvedAt")).isNull();
        assertThat(JsonPath.<Object>read(created, "$.resolution")).isNull();
        assertThat(checked(get(PATH + "/" + id, user()), 200, "Incident")).isEqualTo(created);
        assertThat(checked(get(PATH + "/" + id, worker()), 200, "Incident")).isEqualTo(created);

        String resolved = checked(resolve(id, "New lock", worker()), 200, "Incident");
        assertThat(JsonPath.<String>read(resolved, "$.status")).isEqualTo("RESOLVED");
        assertThat(JsonPath.<String>read(resolved, "$.resolvedBy")).isEqualTo(WORKER.toString());
        assertThat(JsonPath.<String>read(resolved, "$.resolvedAt")).isNotBlank();
        assertThat(JsonPath.<String>read(resolved, "$.resolution")).isEqualTo("New lock");
        assertProblem(resolve(id, "Again", admin()), 409, "INVALID_STATE");
        assertThat(checked(get(PATH + "/" + id, admin()), 200, "Incident")).isEqualTo(resolved);

        assertThat(outbox()).hasSize(1);
        String event = outbox().getFirst();
        assertThat(event).doesNotContain("Broken lock", "New lock");
        assertThat(JsonPath.<String>read(event, "$.payload.incidentId")).isEqualTo(id);
        assertThat(JsonPath.<String>read(event, "$.payload.resourceId")).isEqualTo(RESOURCE.toString());
        assertThat(JsonPath.<String>read(event, "$.payload.type")).isEqualTo("BREAKDOWN");
        assertThat(reported()).isEqualTo(before + 1);
    }

    @Test
    void scopesRetriesToTheReporterAndCountsOnlyNewReports() {
        double before = reported();
        String created = report(RESOURCE, "same", user());
        assertThat(report(RESOURCE, "same", user())).isEqualTo(created);
        String id = JsonPath.read(created, "$.id");
        checked(resolve(id, "Fixed", admin()), 200, "Incident");
        assertThat(report(RESOURCE, "same", user())).isEqualTo(created);
        assertThat(report(RESOURCE, "same", worker())).isNotEqualTo(created);
        assertThat(outbox()).hasSize(2);
        assertThat(reported()).isEqualTo(before + 2);
    }

    @Test
    void rollbackDoesNotCountOrReserveTheKey() {
        double before = reported();
        new TransactionTemplate(txManager).executeWithoutResult(status -> {
            report(RESOURCE, "retry", user());
            assertThat(reported()).isEqualTo(before);
            status.setRollbackOnly();
        });
        assertThat(outbox()).isEmpty();
        assertThat(reported()).isEqualTo(before);
        report(RESOURCE, "retry", user());
        assertThat(reported()).isEqualTo(before + 1);
    }

    @Test
    void filtersBeforeCountingAndPagingFromNewestToOldest() {
        String first = JsonPath.read(report(RESOURCE, "1", user()), "$.id");
        String second = JsonPath.read(report(RESOURCE, "2", worker()), "$.id");
        String third = JsonPath.read(report(UUID.randomUUID(), "3", admin()), "$.id");
        checked(resolve(first, "Repaired", admin()), 200, "Incident");

        assertPage("", user(), 1, first);
        assertPage("?status=REPORTED", user(), 0);
        assertPage("", admin(), 3, third, second, first);
        assertPage("?size=1&page=1", worker(), 3, second);
        assertPage("?resourceId=" + RESOURCE, worker(), 2, second, first);
        assertPage("?resourceId=" + RESOURCE + "&status=REPORTED", admin(), 1, second);
        assertPage("?status=RESOLVED", worker(), 1, first);
        assertThat(outbox()).hasSize(3);
    }

    @Test
    void enforcesIdentityRolesAndOwnership() {
        String body = request(RESOURCE, "Broken lock");
        String system = IDENTITY.bearer(UUID.randomUUID(), "SYSTEM");
        assertProblem(post(body, "k", null), 401, "UNAUTHENTICATED");
        assertProblem(post(body, "k", IDENTITY.forged(USER, "ADMIN")), 401, "UNAUTHENTICATED");
        assertProblem(post(body, "k", system), 403, "FORBIDDEN");
        assertProblem(get(PATH, system), 403, "FORBIDDEN");
        String id = JsonPath.read(report(RESOURCE, "k", user()), "$.id");
        assertProblem(get(PATH + "/" + id, IDENTITY.bearer(UUID.randomUUID(), "USER")), 403, "FORBIDDEN");
        assertProblem(resolve(id, "Fixed", user()), 403, "FORBIDDEN");
        assertProblem(get(PATH + "/" + UUID.randomUUID(), user()), 404, "INCIDENT_NOT_FOUND");
        assertProblem(resolve(UUID.randomUUID().toString(), "Fixed", admin()), 404, "INCIDENT_NOT_FOUND");
        assertThat(outbox()).hasSize(1);
    }

    @Test
    void rejectsInvalidRequests() {
        String body = request(RESOURCE, "Broken lock");
        assertProblem(post("{}", "k", user()), 400, "BAD_REQUEST");
        assertProblem(post(body.replace("BREAKDOWN", "UNKNOWN"), "k", user()), 400, "BAD_REQUEST");
        assertProblem(post(request(RESOURCE, " "), "k", user()), 400, "BAD_REQUEST");
        assertProblem(post(request(RESOURCE, "x".repeat(501)), "k", user()), 400, "BAD_REQUEST");
        assertProblem(post(body, null, user()), 400, "BAD_REQUEST");
        assertProblem(post(body, " ", user()), 400, "INVALID_IDEMPOTENCY_KEY");
        assertProblem(post(body, "x".repeat(201), user()), 400, "INVALID_IDEMPOTENCY_KEY");
        assertProblem(get(PATH + "?status=UNKNOWN", user()), 400, "BAD_REQUEST");
        assertProblem(get(PATH + "?resourceId=bad", user()), 400, "BAD_REQUEST");
        assertProblem(get(PATH + "?page=-1", user()), 400, "BAD_REQUEST");
        assertProblem(get(PATH + "?size=101", user()), 400, "BAD_REQUEST");
        String id = JsonPath.read(report(RESOURCE, "k", user()), "$.id");
        assertProblem(resolve(id, "", worker()), 400, "BAD_REQUEST");
        assertProblem(resolve(id, "x".repeat(501), worker()), 400, "BAD_REQUEST");
        assertPage("?status=REPORTED", user(), 1, id);
        assertThat(outbox()).hasSize(1);
    }
}
