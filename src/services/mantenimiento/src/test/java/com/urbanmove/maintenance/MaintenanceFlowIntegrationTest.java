package com.urbanmove.maintenance;

import com.jayway.jsonpath.JsonPath;
import com.urbanmove.maintenance.adapter.in.events.EventConsumer;
import com.urbanmove.maintenance.contract.Contracts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/** Flujo de mantenimiento completo: evento de entrada, API con JWT y eventos en el outbox, con PostgreSQL real. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MaintenanceFlowIntegrationTest {

    private static final FakeIdentity IDENTITY = new FakeIdentity();
    private static final FakeAvailability AVAILABILITY = new FakeAvailability();
    private static final String PATH = "/api/v1/maintenance-orders";
    private static final UUID WORKER = UUID.randomUUID();
    private static final String ZONE = "11112222-3333-4444-5555-666677778888";
    private static final String EXAMPLE_EVENT_ID = "\"eventId\": \"[^\"]+\"";
    private static final String CORRELATION = "c1d2e3f4-5a6b-4c7d-8e9f-0a1b2c3d4e5f";

    @Autowired
    MockMvcTester mvc;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    EventConsumer consumer;

    @DynamicPropertySource
    static void identity(DynamicPropertyRegistry registry) {
        registry.add("urbanmove.auth.jwks-uri", IDENTITY::jwksUri);
        registry.add("urbanmove.availability.base-url", AVAILABILITY::baseUrl);
    }

    @BeforeEach
    void clean() {
        AVAILABILITY.answer("AVAILABLE");
        jdbc.sql("TRUNCATE maintenance_order, maintenance_task, idempotency_key, processed_event, outbox").update();
    }

    private static String worker() {
        return IDENTITY.bearer(WORKER, "MAINTENANCE");
    }

    private MvcTestResult post(String path, String body) {
        return post(path, body, worker(), UUID.randomUUID().toString());
    }

    private MvcTestResult post(String path, String body, String authorization, String key) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(body)
                .header("Idempotency-Key", key).header("Authorization", authorization).exchange();
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri(path).header("Authorization", worker()).exchange();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String ok(MvcTestResult result, int status, String expectedState) {
        assertThat(result).hasStatus(status);
        Contracts.assertMatchesApiSchema("MaintenanceOrder", body(result));
        assertThat((String) JsonPath.read(body(result), "$.status")).isEqualTo(expectedState);
        return JsonPath.read(body(result), "$.id");
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
        Contracts.assertMatchesApiSchema("Problem", body(result));
    }

    private static String openRequest(UUID resource) {
        return "{\"resourceId\":\"" + resource + "\",\"type\":\"RECHARGE\"}";
    }

    private String open(UUID resource) {
        return ok(post(PATH, openRequest(resource)), 201, "OPEN");
    }

    private List<String> outboxTypes() {
        List<String> events = jdbc.sql("SELECT envelope::text FROM outbox ORDER BY occurred_at").query(String.class).list();
        events.forEach(event -> Contracts.assertValidEvent(JsonPath.read(event, "$.eventType"), event));
        return events.stream().map(event -> JsonPath.<String>read(event, "$.eventType")).toList();
    }

    @Test
    void fromLowBatteryToTheStreetAgain() {
        consumer.consume(Contracts.eventExample("VehicleBatteryLow"));

        MvcTestResult page = get(PATH + "?status=OPEN");
        Contracts.assertMatchesApiSchema("MaintenanceOrderPage", body(page));
        assertThat((String) JsonPath.read(body(page), "$.items[0].reason")).isEqualTo("LOW_BATTERY");
        assertThat((String) JsonPath.read(body(page), "$.items[0].type")).isEqualTo("RECHARGE");
        String order = PATH + "/" + JsonPath.read(body(page), "$.items[0].id");

        ok(post(order + "/assign", "{}"), 200, "OPEN");
        ok(post(order + "/withdraw", ""), 200, "IN_PROGRESS");
        MvcTestResult started = post(order + "/tasks", "{\"type\":\"RECHARGE\"}");
        ok(started, 200, "IN_PROGRESS");
        String task = JsonPath.read(body(started), "$.tasks[0].id");
        ok(post(order + "/tasks/" + task + "/finish", "{\"notes\":\"Battery at 100 %\"}"), 200, "IN_PROGRESS");
        ok(post(order + "/return", "{\"zoneId\":\"" + ZONE + "\"}"), 200, "COMPLETED");

        MvcTestResult read = get(order);
        ok(read, 200, "COMPLETED");
        assertThat((String) JsonPath.read(body(read), "$.assigneeId")).isEqualTo(WORKER.toString());
        assertThat((String) JsonPath.read(body(read), "$.returnZoneId")).isEqualTo(ZONE);
        assertThat((String) JsonPath.read(body(read), "$.tasks[0].notes")).isEqualTo("Battery at 100 %");

        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated", "VehicleWithdrawnForMaintenance",
                "MaintenanceTaskStarted", "MaintenanceTaskFinished", "VehicleReturnedToService");
        assertThat(jdbc.sql("SELECT correlation_id::text FROM outbox WHERE type = 'MaintenanceOrderCreated'")
                .query(String.class).single()).as("sigue la correlación del evento").isEqualTo(CORRELATION);
    }

    @Test
    void theSameEventOrASecondOneDoNotOpenAnotherOrder() {
        String event = Contracts.eventExample("VehicleBatteryLow");
        consumer.consume(event);
        consumer.consume(event);
        consumer.consume(Contracts.eventExample("MaintenanceRequired")
                .replaceFirst(EXAMPLE_EVENT_ID, "\"eventId\": \"" + UUID.randomUUID() + "\""));

        assertThat(jdbc.sql("SELECT COUNT(*) FROM maintenance_order").query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM processed_event").query(Long.class).single()).isEqualTo(2);
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated");
    }

    @Test
    void aResourceHasOneActiveOrderAndCanHaveAnotherLater() {
        UUID resource = UUID.randomUUID();
        String first = open(resource);
        assertProblem(post(PATH, openRequest(resource)), 409, "ACTIVE_ORDER_EXISTS");

        ok(post(PATH + "/" + first + "/cancel", ""), 200, "CANCELLED");
        open(resource);

        assertThat((Integer) JsonPath.read(body(get(PATH + "?resourceId=" + resource)), "$.total")).isEqualTo(2);
    }

    @Test
    void repeatingTheKeyReturnsTheOriginalOrder() {
        String request = openRequest(UUID.randomUUID());
        MvcTestResult first = post(PATH, request, worker(), "same");
        post(PATH + "/" + JsonPath.read(body(first), "$.id") + "/withdraw", "");

        assertThat(body(post(PATH, request, worker(), "same"))).isEqualTo(body(first));
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated", "VehicleWithdrawnForMaintenance");
    }

    @Test
    void theSameKeyWithOtherDataIsAConflict() {
        UUID resource = UUID.randomUUID();
        ok(post(PATH, openRequest(resource), worker(), "same"), 201, "OPEN");

        assertProblem(post(PATH, openRequest(UUID.randomUUID()), worker(), "same"), 409, "IDEMPOTENCY_KEY_CONFLICT");
        assertProblem(post(PATH, openRequest(resource).replace("RECHARGE", "REPAIR"), worker(), "same"), 409,
                "IDEMPOTENCY_KEY_CONFLICT");
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated");
    }

    @ParameterizedTest
    @ValueSource(strings = {"RESERVED", "IN_USE", "WITHDRAWN", "SOMETHING_NEW"})
    void aBusyVehicleIsNotWithdrawn(String state) {
        String order = PATH + "/" + open(UUID.randomUUID());
        AVAILABILITY.answer(state);

        assertProblem(post(order + "/withdraw", ""), 409, "RESOURCE_BUSY");

        ok(get(order), 200, "OPEN");
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated");
        assertThat(AVAILABILITY.authorization()).as("pregunta con el token del operario").startsWith("Bearer ");
        AVAILABILITY.answer("LOW_BATTERY");
        ok(post(order + "/withdraw", ""), 200, "IN_PROGRESS");
    }

    @Test
    void withoutAnAnswerFromAvailabilityTheOrderStaysOpen() {
        String order = PATH + "/" + open(UUID.randomUUID());

        AVAILABILITY.fail(404);
        assertProblem(post(order + "/withdraw", ""), 404, "RESOURCE_NOT_FOUND");
        AVAILABILITY.fail(500);
        assertProblem(post(order + "/withdraw", ""), 503, "AVAILABILITY_UNREACHABLE");
        assertThat(AVAILABILITY.requests()).as("reintenta dos veces").isEqualTo(3);

        ok(get(order), 200, "OPEN");
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated");
        AVAILABILITY.answer("AVAILABLE");
        ok(post(order + "/withdraw", ""), 200, "IN_PROGRESS");
        assertProblem(post(order + "/withdraw", ""), 409, "INVALID_STATE");
        assertThat(AVAILABILITY.requests()).as("no pregunta si la orden ya no está abierta").isEqualTo(1);
    }

    @Test
    void cancellingTellsTheOthers() {
        String id = open(UUID.randomUUID());

        ok(post(PATH + "/" + id + "/cancel", ""), 200, "CANCELLED");

        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated", "MaintenanceOrderCancelled");
        assertThat(jdbc.sql("SELECT envelope -> 'payload' ->> 'maintenanceOrderId' FROM outbox "
                + "WHERE type = 'MaintenanceOrderCancelled'").query(String.class).single()).isEqualTo(id);
    }

    @Test
    void anOrderRemembersTheIncidentThatCausedIt() {
        String required = Contracts.eventExample("MaintenanceRequired");
        String incident = JsonPath.read(required, "$.payload.incidentId");
        consumer.consume(required);

        assertThat((String) JsonPath.read(body(get(PATH)), "$.items[0].incidentId")).isEqualTo(incident);
        assertThat(jdbc.sql("SELECT envelope -> 'payload' ->> 'incidentId' FROM outbox").query(String.class).single())
                .isEqualTo(incident);
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated");
    }

    @Test
    void explainsWhyAnOperationIsNotPossible() {
        String order = PATH + "/" + open(UUID.randomUUID());
        String zone = "{\"zoneId\":\"" + ZONE + "\"}";

        assertProblem(post(order + "/tasks", "{\"type\":\"REPAIR\"}"), 409, "INVALID_STATE");
        ok(post(order + "/withdraw", ""), 200, "IN_PROGRESS");
        assertProblem(post(order + "/cancel", ""), 409, "INVALID_STATE");
        assertProblem(post(order + "/return", zone), 409, "NO_FINISHED_TASK");
        ok(post(order + "/tasks", "{\"type\":\"REPAIR\"}"), 200, "IN_PROGRESS");
        assertProblem(post(order + "/return", zone), 409, "TASK_IN_PROGRESS");
        assertProblem(post(order + "/tasks/" + UUID.randomUUID() + "/finish", "{}"), 404, "TASK_NOT_FOUND");
        assertProblem(post(order + "/tasks", "{}"), 400, "BAD_REQUEST");
        assertProblem(post(order + "/return", "{}"), 400, "BAD_REQUEST");
        assertProblem(post(PATH + "/" + UUID.randomUUID() + "/withdraw", ""), 404, "MAINTENANCE_ORDER_NOT_FOUND");
        assertProblem(get(PATH + "?status=LOST"), 400, "BAD_REQUEST");
    }

    @Test
    void onlyMaintenanceStaffCanUseIt() {
        String order = PATH + "/" + open(UUID.randomUUID());
        String user = IDENTITY.bearer(UUID.randomUUID(), "USER");

        assertProblem(mvc.get().uri(PATH).exchange(), 401, "UNAUTHENTICATED");
        assertProblem(post(PATH, openRequest(UUID.randomUUID()), user, "k"), 403, "FORBIDDEN");
        for (String action : List.of("/withdraw", "/cancel")) {
            assertProblem(post(order + action, "", user, "k"), 403, "FORBIDDEN");
        }
        assertProblem(mvc.get().uri(order).header("Authorization", user).exchange(), 403, "FORBIDDEN");
    }

    @Test
    void twoSimultaneousWithdrawalsPublishOnlyOnce() throws Exception {
        String withdraw = PATH + "/" + open(UUID.randomUUID()) + "/withdraw";
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            Callable<Integer> attempt = () -> post(withdraw, "").getResponse().getStatus();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : executor.invokeAll(Collections.nCopies(8, attempt))) {
                statuses.add(result.get());
            }
            assertThat(statuses).containsOnlyOnce(200).allMatch(status -> status == 200 || status == 409);
        } finally {
            executor.shutdownNow();
        }
        assertThat(outboxTypes()).containsExactly("MaintenanceOrderCreated", "VehicleWithdrawnForMaintenance");
    }

    @Test
    void exposesTheOpenOrdersMetric() {
        open(UUID.randomUUID());
        open(UUID.randomUUID());

        MvcTestResult metric = mvc.get().uri("/actuator/metrics/maintenance_orders_open").exchange();

        assertThat(metric).hasStatus(200);
        assertThat((Double) JsonPath.read(body(metric), "$.measurements[0].value")).isEqualTo(2.0);
    }
}
