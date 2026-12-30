package com.urbanmove.relocation.adapter.in.sqs;

import com.urbanmove.relocation.TestcontainersConfiguration;
import com.urbanmove.relocation.contract.Contracts;
import com.urbanmove.relocation.contract.HotspotExample;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

// El cierre del contexto evita que el listener siga leyendo durante otros tests.
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DirtiesContext
class SqsEventListenerTest {

    private static final String QUEUE = "recolocacion-demanda-queue";
    private static final String DLQ = "recolocacion-test-dlq";
    private static final GenericContainer<?> SQS =
            new GenericContainer<>(DockerImageName.parse("softwaremill/elasticmq-native:latest")).withExposedPorts(9324);
    private static SqsAsyncClient client;

    @DynamicPropertySource
    static void sqs(DynamicPropertyRegistry registry) {
        SQS.start();
        String endpoint = "http://" + SQS.getHost() + ":" + SQS.getMappedPort(9324);
        client = SqsAsyncClient.builder()
                .endpointOverride(URI.create(endpoint))
                .region(Region.US_EAST_1)
                // ElasticMQ no valida credenciales: son valores de prueba, no secretos.
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")))
                .build();
        String dlqArn = createQueue(DLQ, Map.of());
        // Visibilidad de 1 s para que los reintentos del test sean rápidos; los 3 intentos son los acordados.
        createQueue(QUEUE, Map.of(
                QueueAttributeName.VISIBILITY_TIMEOUT, "1",
                QueueAttributeName.REDRIVE_POLICY,
                "{\"deadLetterTargetArn\":\"" + dlqArn + "\",\"maxReceiveCount\":\"3\"}"));

        registry.add("urbanmove.events.sqs.enabled", () -> "true");
        registry.add("urbanmove.events.sqs.queues", () -> QUEUE);
        registry.add("spring.cloud.aws.sqs.endpoint", () -> endpoint);
        registry.add("spring.cloud.aws.region.static", () -> "us-east-1");
        registry.add("spring.cloud.aws.credentials.access-key", () -> "test");
        registry.add("spring.cloud.aws.credentials.secret-key", () -> "test");
    }

    @Autowired
    JdbcClient jdbc;

    @AfterAll
    static void closeClient() {
        client.close();
    }

    @Test
    void createsOrdersFromRawAndSnsWrappedHotspots() {
        String example = HotspotExample.message();
        UUID anotherZone = UUID.randomUUID();
        String wrapped = example.replace("11112222-3333-4444-5555-666677778888", anotherZone.toString())
                .replaceFirst("\"eventId\": \"[^\"]+\"", "\"eventId\": \"" + UUID.randomUUID() + "\"");
        Contracts.assertValidEvent("DemandHotspotDetected", example);
        Contracts.assertValidEvent("DemandHotspotDetected", wrapped);
        send(example);
        send(JsonMapper.builder().build().writeValueAsString(Map.of(
                "Type", "Notification",
                "MessageId", UUID.randomUUID().toString(),
                "TopicArn", "arn:aws:sns:us-east-1:000000000000:urbanmove-demanda-events",
                "Message", wrapped)));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(jdbc.sql("SELECT to_zone_id FROM relocation_order WHERE origin = 'DEMAND' AND status = 'OPEN'")
                    .query(UUID.class).list()).containsExactlyInAnyOrder(
                            UUID.fromString("11112222-3333-4444-5555-666677778888"), anotherZone);
            assertThat(jdbc.sql("SELECT envelope::text FROM outbox").query(String.class).list())
                    .hasSize(2).allSatisfy(event -> Contracts.assertValidEvent("RelocationOrderCreated", event));
        });
    }

    @Test
    void anUnsupportedSchemaVersionEndsInTheDlq() {
        UUID eventId = UUID.randomUUID();
        String unsupported = HotspotExample.message().replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")
                .replaceFirst("\"eventId\": \"[^\"]+\"", "\"eventId\": \"" + eventId + "\"");
        send(unsupported);

        Optional<String> inDlq = Optional.empty();
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        while (inDlq.isEmpty() && Instant.now().isBefore(deadline)) {
            inDlq = client.receiveMessage(r -> r.queueUrl(url(DLQ)).waitTimeSeconds(1)).join().messages().stream()
                    .map(m -> m.body()).filter(body -> body.contains(eventId.toString())).findFirst();
        }
        assertThat(inDlq).contains(unsupported);
        assertThat(jdbc.sql("SELECT event_id FROM processed_event WHERE event_id = :id").param("id", eventId)
                .query(UUID.class).optional()).isEmpty();
    }

    private static void send(String body) {
        client.sendMessage(r -> r.queueUrl(url(QUEUE)).messageBody(body)).join();
    }

    private static String url(String queue) {
        return client.getQueueUrl(r -> r.queueName(queue)).join().queueUrl();
    }

    /** Crea la cola y devuelve su ARN. */
    private static String createQueue(String name, Map<QueueAttributeName, String> attributes) {
        String url = client.createQueue(r -> r.queueName(name).attributes(attributes)).join().queueUrl();
        return client.getQueueAttributes(r -> r.queueUrl(url).attributeNames(QueueAttributeName.QUEUE_ARN))
                .join().attributes().get(QueueAttributeName.QUEUE_ARN);
    }
}
