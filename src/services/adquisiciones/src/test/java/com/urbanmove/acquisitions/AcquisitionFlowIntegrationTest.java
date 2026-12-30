package com.urbanmove.acquisitions;

import com.jayway.jsonpath.JsonPath;
import com.urbanmove.acquisitions.contract.Contracts;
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

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** De la petición HTTP con su JWT al evento en el outbox, contra PostgreSQL real y contra los contratos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AcquisitionFlowIntegrationTest {

    private static final FakeIdentity IDENTITY = new FakeIdentity();
    private static final String PATH = "/api/v1/acquisitions";
    private static final UUID WORKER = UUID.randomUUID();
    private static final String ZONE = "11112222-3333-4444-5555-666677778888";

    @Autowired
    MockMvcTester mvc;
    @Autowired
    JdbcClient jdbc;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry registry) {
        registry.add("urbanmove.auth.jwks-uri", IDENTITY::jwksUri);
    }

    @BeforeEach
    void clean() {
        jdbc.sql("TRUNCATE acquisition, acquired_resource, idempotency_key, outbox").update();
    }

    private static String request(int quantity, String extra) {
        return "{\"resourceType\":\"BIKE\",\"model\":\"Urban 3\",\"quantity\":" + quantity
                + ",\"initialZoneId\":\"" + ZONE + "\"" + extra + "}";
    }

    private MvcTestResult post(String body, String key, String authorization) {
        var request = mvc.post().uri(PATH).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Idempotency-Key", key);
        return (authorization == null ? request : request.header("Authorization", authorization)).exchange();
    }

    private MvcTestResult get(String path, String authorization) {
        return mvc.get().uri(path).header("Authorization", authorization).exchange();
    }

    private static String worker() {
        return IDENTITY.bearer(WORKER, "MAINTENANCE");
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
        Contracts.assertMatchesApiSchema("Problem", body(result));
    }

    private List<String> outbox() {
        return jdbc.sql("SELECT envelope::text FROM outbox").query(String.class).list();
    }

    @Test
    void registersThePurchaseAndAnnouncesEveryResource() {
        MvcTestResult created = post(request(3, ",\"purchasedAt\":\"2026-12-01T10:00:00Z\""), "k1", worker());

        assertThat(created).hasStatus(201);
        Contracts.assertMatchesApiSchema("Acquisition", body(created));
        String id = JsonPath.read(body(created), "$.id");
        assertThat(created.getResponse().getHeader("Location")).endsWith(PATH + "/" + id);
        List<String> resources = JsonPath.read(body(created), "$.resourceIds");
        assertThat(resources).hasSize(3);

        List<String> events = outbox();
        assertThat(events).hasSize(3).allSatisfy(event -> Contracts.assertValidEvent("VehiclePurchased", event));
        assertThat(events).extracting(event -> JsonPath.<String>read(event, "$.payload.resourceId"))
                .containsExactlyInAnyOrderElementsOf(resources);

        MvcTestResult read = get(PATH + "/" + id, worker());
        assertThat(read).hasStatus(200);
        assertThat(body(read)).isEqualTo(body(created));

        MvcTestResult page = get(PATH, IDENTITY.bearer(UUID.randomUUID(), "ADMIN"));
        Contracts.assertMatchesApiSchema("AcquisitionPage", body(page));
        assertThat(page).bodyJson().extractingPath("$.total").isEqualTo(1);
    }

    @Test
    void repeatingTheKeyReturnsTheSamePurchaseWithoutNewEvents() {
        MvcTestResult first = post(request(2, ""), "same", worker());
        MvcTestResult second = post(request(2, ""), "same", worker());

        assertThat(second).hasStatus(201);
        assertThat(body(second)).isEqualTo(body(first));
        assertThat(outbox()).hasSize(2);
    }

    @Test
    void theSameKeyWithOtherDataIsAConflict() {
        String date = ",\"purchasedAt\":\"2026-12-01T10:00:00.123456789Z\"";
        MvcTestResult dated = post(request(2, date), "dated", worker());
        post(request(2, ""), "undated", worker());

        assertThat(body(post(request(2, date), "dated", worker()))).isEqualTo(body(dated));
        assertProblem(post(request(3, date), "dated", worker()), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertProblem(post(request(2, ""), "dated", worker()), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertProblem(post(request(2, date), "undated", worker()), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertThat(outbox()).hasSize(4);
    }

    @Test
    void onlyOperatorsCanUseIt() {
        assertProblem(post(request(1, ""), "k", null), 401, "UNAUTHENTICATED");
        assertProblem(post(request(1, ""), "k", IDENTITY.forged(WORKER, "ADMIN")), 401, "UNAUTHENTICATED");
        assertProblem(post(request(1, ""), "k", IDENTITY.bearer(WORKER, "USER")), 403, "FORBIDDEN");
        assertProblem(get(PATH, IDENTITY.bearer(WORKER, "USER")), 403, "FORBIDDEN");
        assertThat(outbox()).isEmpty();
    }

    @Test
    void rejectsInvalidRequests() {
        assertProblem(post(request(0, ""), "k", worker()), 400, "BAD_REQUEST");
        assertProblem(post(request(101, ""), "k", worker()), 400, "BAD_REQUEST");
        assertProblem(post("{}", "k", worker()), 400, "BAD_REQUEST");
        assertProblem(post(request(1, ""), " ", worker()), 400, "INVALID_IDEMPOTENCY_KEY");
        assertProblem(post(request(1, ",\"purchasedAt\":\"2999-01-01T00:00:00Z\""), "k", worker()), 400,
                "INVALID_ACQUISITION");
        assertProblem(get(PATH + "/" + UUID.randomUUID(), worker()), 404, "ACQUISITION_NOT_FOUND");
        assertProblem(get(PATH + "?size=101", worker()), 400, "BAD_REQUEST");
        assertThat(outbox()).isEmpty();
    }

    @Test
    void theAppCanCallItFromTheBrowser() {
        assertThat(mvc.options().uri(PATH).header("Origin", "http://localhost:5174")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,idempotency-key").exchange())
                .hasStatus(200).hasHeader("Access-Control-Allow-Origin", "http://localhost:5174");
    }
}
