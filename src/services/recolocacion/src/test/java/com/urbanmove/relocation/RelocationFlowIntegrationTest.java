package com.urbanmove.relocation;

import com.jayway.jsonpath.JsonPath;
import com.urbanmove.relocation.adapter.in.events.EventConsumer;
import com.urbanmove.relocation.application.port.out.RelocationOrderRepository;
import com.urbanmove.relocation.contract.Contracts;
import com.urbanmove.relocation.contract.HotspotExample;
import com.urbanmove.relocation.domain.RelocationOrder;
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

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RelocationFlowIntegrationTest {

    private static final FakeIdentity IDENTITY = new FakeIdentity();
    private static final String PATH = "/api/v1/relocation-orders";
    private static final UUID WORKER = UUID.randomUUID();
    private static final UUID FROM = UUID.randomUUID();
    private static final UUID TO = UUID.randomUUID();

    @Autowired
    MockMvcTester mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    MeterRegistry metrics;
    @Autowired
    EventConsumer consumer;
    @Autowired
    RelocationOrderRepository orders;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry registry) {
        registry.add("urbanmove.auth.jwks-uri", IDENTITY::jwksUri);
    }

    @BeforeEach
    void clean() {
        jdbc.sql("TRUNCATE relocation_order, relocated_resource, processed_event, idempotency_key, outbox").update();
    }

    @AfterEach
    void validateEveryEvent() {
        for (String event : outbox()) {
            Contracts.assertValidEvent(JsonPath.read(event, "$.eventType"), event);
        }
    }

    private List<String> outbox() {
        return jdbc.sql("SELECT envelope::text FROM outbox").query(String.class).list();
    }

    private static String worker() {
        return IDENTITY.bearer(WORKER, "MAINTENANCE");
    }

    private static String request(int quantity) {
        return """
                {"fromZoneId":"%s","toZoneId":"%s","resourceType":"BIKE","quantity":%d}
                """.formatted(FROM, TO, quantity);
    }

    private MvcTestResult post(String path, String body, String key, String authorization) {
        var request = mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return request.exchange();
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

    private String create(String body, String key) {
        MvcTestResult result = post(PATH, body, key, worker());
        String created = checked(result, 201, "RelocationOrder");
        assertThat(result.getResponse().getHeader("Location")).endsWith(PATH + "/" + JsonPath.read(created, "$.id"));
        return created;
    }

    private String change(String path, String body, String status) {
        String order = checked(post(path, body, null, worker()), 200, "RelocationOrder");
        assertThat(JsonPath.<String>read(order, "$.status")).isEqualTo(status);
        return order;
    }

    private double completedCount() {
        return metrics.get("relocation_orders_completed_total").tag("service", "recolocacion").counter().count();
    }

    @Test
    void completesAPartialMoveAndPublishesOneEventPerVehicle() {
        double before = completedCount();
        String created = create(request(3), "key");
        String id = JsonPath.read(created, "$.id");
        String path = PATH + "/" + id;
        assertThat(JsonPath.<String>read(created, "$.status")).isEqualTo("OPEN");
        assertThat(JsonPath.<String>read(created, "$.origin")).isEqualTo("MANUAL");
        assertThat(checked(get(path, worker()), 200, "RelocationOrder")).isEqualTo(created);
        String assigned = change(path + "/assign", "{}", "ASSIGNED");
        assertThat(JsonPath.<String>read(assigned, "$.assigneeId")).isEqualTo(WORKER.toString());
        UUID other = UUID.randomUUID();
        String reassigned = change(path + "/assign", "{\"assigneeId\":\"" + other + "\"}", "ASSIGNED");
        assertThat(JsonPath.<String>read(reassigned, "$.assigneeId")).isEqualTo(other.toString());
        change(path + "/start", "", "IN_PROGRESS");
        assertProblem(post(path + "/cancel", "", null, worker()), 409, "INVALID_STATE");
        String first = UUID.randomUUID().toString();
        String second = UUID.randomUUID().toString();
        String moved = "{\"resourceIds\":[\"" + first + "\",\"" + second + "\"]}";
        String completed = change(path + "/complete", moved, "COMPLETED");
        assertThat(JsonPath.<Integer>read(completed, "$.quantity")).isEqualTo(3);
        assertThat(JsonPath.<List<String>>read(completed, "$.movedResourceIds")).containsExactly(first, second);
        assertThat(checked(get(path, worker()), 200, "RelocationOrder")).isEqualTo(completed);
        assertProblem(post(path + "/complete", moved, null, worker()), 409, "INVALID_STATE");
        assertThat(completedCount()).isEqualTo(before + 1);
        assertThat(create(request(3), "key")).isEqualTo(created);

        List<String> events = outbox();
        assertThat(events).extracting(event -> JsonPath.<String>read(event, "$.eventType"))
                .containsExactlyInAnyOrder("RelocationOrderCreated", "RelocationOrderCompleted",
                        "VehicleRelocated", "VehicleRelocated");
        assertThat(events).allSatisfy(event -> {
            assertThat(JsonPath.<String>read(event, "$.payload.orderId")).isEqualTo(id);
            assertThat(JsonPath.<String>read(event, "$.payload.fromZoneId")).isEqualTo(FROM.toString());
            assertThat(JsonPath.<String>read(event, "$.payload.toZoneId")).isEqualTo(TO.toString());
        });
        String closed = events.stream().filter(event -> event.contains("RelocationOrderCompleted"))
                .findFirst().orElseThrow();
        assertThat(JsonPath.<Integer>read(closed, "$.payload.quantity")).isEqualTo(2);
        assertThat(JsonPath.<String>read(closed, "$.payload.resourceType")).isEqualTo("BIKE");
        assertThat(events).filteredOn(event -> event.contains("VehicleRelocated"))
                .extracting(event -> JsonPath.<String>read(event, "$.payload.resourceId"))
                .containsExactlyInAnyOrder(first, second);
    }

    @Test
    void aStaleReassignmentDoesNotReplaceTheNewAssignee() {
        String path = PATH + "/" + JsonPath.read(create(request(1), "key"), "$.id");
        String id = JsonPath.read(change(path + "/assign", "{}", "ASSIGNED"), "$.id");
        RelocationOrder read = orders.findById(UUID.fromString(id)).orElseThrow();
        UUID winner = UUID.randomUUID();

        assertThat(orders.updateIfUnchanged(read.assign(winner), read)).isTrue();
        assertThat(orders.updateIfUnchanged(read.assign(UUID.randomUUID()), read)).isFalse();

        assertThat(orders.findById(read.id()).orElseThrow().assigneeId()).isEqualTo(winner);
    }

    @Test
    void enforcesActiveOrdersAndReleasesTheDestinationOnCancellation() {
        String created = create(request(50), "first");
        String path = PATH + "/" + JsonPath.read(created, "$.id");
        assertThat(create(request(50), "first")).isEqualTo(created);
        assertProblem(post(PATH, request(1), "first", worker()), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertProblem(post(path + "/start", "", null, worker()), 409, "INVALID_STATE");
        assertProblem(post(PATH, request(1), "next", worker()), 409, "ACTIVE_ORDER_EXISTS");
        create(request(1).replace("BIKE", "SCOOTER"), "scooter");
        change(path + "/assign", "{}", "ASSIGNED");
        assertProblem(post(PATH, request(1), "next", worker()), 409, "ACTIVE_ORDER_EXISTS");
        change(path + "/cancel", "", "CANCELLED");
        assertProblem(post(path + "/assign", "{}", null, worker()), 409, "INVALID_STATE");
        String replacement = create(request(1), "next");
        create(request(1).replace(TO.toString(), UUID.randomUUID().toString()), "elsewhere");

        String admin = IDENTITY.bearer(UUID.randomUUID(), "ADMIN");
        String page = checked(get(PATH + "?status=OPEN&toZoneId=" + TO + "&size=1", admin), 200, "RelocationOrderPage");
        assertThat(JsonPath.<Integer>read(page, "$.total")).isEqualTo(2);
        assertThat(JsonPath.<String>read(page, "$.items[0].id")).isEqualTo(JsonPath.<String>read(replacement, "$.id"));
        assertThat(outbox()).hasSize(4);
    }

    @Test
    void onlyOperatorsCanReadOrChangeOrders() {
        String user = IDENTITY.bearer(WORKER, "USER");
        String path = PATH + "/" + UUID.randomUUID();
        assertProblem(post(PATH, request(1), "key", null), 401, "UNAUTHENTICATED");
        assertProblem(post(PATH, request(1), "key", IDENTITY.forged(WORKER, "ADMIN")), 401, "UNAUTHENTICATED");
        assertProblem(post(PATH, request(1), "key", user), 403, "FORBIDDEN");
        assertProblem(get(PATH, user), 403, "FORBIDDEN");
        assertProblem(get(path, user), 403, "FORBIDDEN");
        for (String action : List.of("assign", "start", "cancel", "complete")) {
            assertProblem(post(path + "/" + action, "{\"resourceIds\":[\"" + FROM + "\"]}", null, user),
                    403, "FORBIDDEN");
        }
        assertThat(outbox()).isEmpty();
    }

    @Test
    void rejectsInvalidRequests() {
        assertProblem(post(PATH, request(1).replace(FROM.toString(), TO.toString()), "k", worker()), 400, "SAME_ZONE");
        assertProblem(post(PATH, request(0), "k", worker()), 400, "BAD_REQUEST");
        assertProblem(post(PATH, request(51), "k", worker()), 400, "BAD_REQUEST");
        assertProblem(post(PATH, "{}", "k", worker()), 400, "BAD_REQUEST");
        assertProblem(post(PATH, request(1), null, worker()), 400, "BAD_REQUEST");
        assertProblem(post(PATH, request(1), " ", worker()), 400, "INVALID_IDEMPOTENCY_KEY");
        assertProblem(get(PATH + "?size=101", worker()), 400, "BAD_REQUEST");
        assertProblem(get(PATH + "/" + UUID.randomUUID(), worker()), 404, "RELOCATION_ORDER_NOT_FOUND");
        assertThat(outbox()).isEmpty();

        String path = PATH + "/" + JsonPath.read(create(request(2), "k"), "$.id");
        change(path + "/assign", "{}", "ASSIGNED");
        change(path + "/start", "", "IN_PROGRESS");
        assertProblem(post(PATH, request(1), "other", worker()), 409, "ACTIVE_ORDER_EXISTS");
        for (String ids : List.of("[]", "[null]", "[\"%s\",\"%s\"]".formatted(FROM, FROM),
                "[\"%s\",\"%s\",\"%s\"]".formatted(FROM, TO, WORKER))) {
            assertProblem(post(path + "/complete", "{\"resourceIds\":" + ids + "}", null, worker()),
                    400, "INVALID_MOVED_RESOURCES");
        }
        assertThat(outbox()).hasSize(1);
    }

    @Test
    void preservesCorrelationAndConsumesSkippedHotspotsExactlyOnce() {
        String example = HotspotExample.message();
        consumer.consume(example);
        consumer.consume(example);
        String eventId = JsonPath.read(example, "$.eventId");
        consumer.consume(example.replace(eventId, UUID.randomUUID().toString()));
        consumer.consume(example.replace(eventId, UUID.randomUUID().toString()).replace("suggestedQuantity", "extra"));
        String from = JsonPath.read(example, "$.payload.suggestedFromZoneId");
        String to = JsonPath.read(example, "$.payload.zoneId");
        consumer.consume(example.replace(eventId, UUID.randomUUID().toString()).replace(from, to));
        assertThat(jdbc.sql("SELECT count(*) FROM processed_event").query(Long.class).single()).isEqualTo(4L);
        assertThat(outbox()).hasSize(1);
        String event = outbox().getFirst();
        assertThat(JsonPath.<String>read(event, "$.correlationId")).isEqualTo(JsonPath.<String>read(example, "$.correlationId"));
        String path = PATH + "/" + JsonPath.read(event, "$.payload.orderId");
        String order = checked(get(path, worker()), 200, "RelocationOrder");
        assertThat(JsonPath.<String>read(order, "$.origin")).isEqualTo("DEMAND");
    }
}
