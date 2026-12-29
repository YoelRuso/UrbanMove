package com.urbanmove.inventory.adapter.in.sqs;

import com.urbanmove.inventory.TestcontainersConfiguration;
import com.urbanmove.inventory.application.port.in.AssetQueries;
import com.urbanmove.inventory.application.port.in.Requester;
import com.urbanmove.inventory.application.port.in.Role;
import com.urbanmove.inventory.contract.Contracts;
import com.urbanmove.inventory.domain.ResourceId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba el listener contra un SQS real: ElasticMQ, compatible con la API de SQS y sin token, para que
 * también corra en la CI. Comprueba los dos formatos de SNS y que un mensaje que falla acaba en la DLQ tras
 * tres intentos.
 */
// DirtiesContext cierra el listener al acabar, para que no siga leyendo de ElasticMQ en otros tests.
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DirtiesContext
class SqsEventListenerTest {

    private static final String QUEUE = "inventario-adquisiciones-queue";
    private static final String DLQ = "inventario-test-dlq";
    private static final String EXAMPLE_RESOURCE = "f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f";
    private static final Requester ADMIN = new Requester(UUID.randomUUID(), Set.of(Role.ADMIN));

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
    AssetQueries queries;

    @Test
    void registersAssetsFromRawAndSnsWrappedMessages() {
        UUID raw = UUID.randomUUID();
        UUID wrapped = UUID.randomUUID();

        send(purchase(raw, UUID.randomUUID()));
        send(JsonMapper.builder().build().writeValueAsString(Map.of(
                "Type", "Notification",
                "MessageId", UUID.randomUUID().toString(),
                "TopicArn", "arn:aws:sns:us-east-1:000000000000:urbanmove-adquisiciones-events",
                "Message", purchase(wrapped, UUID.randomUUID()))));

        assertThat(waitUntilRegistered(raw)).as("entrega en bruto").isTrue();
        assertThat(waitUntilRegistered(wrapped)).as("notificación de SNS").isTrue();
    }

    @Test
    void aMessageThatKeepsFailingEndsInTheDlq() {
        UUID resource = UUID.randomUUID();
        send(purchase(resource, UUID.randomUUID()));
        assertThat(waitUntilRegistered(resource)).isTrue();

        // Otro VehiclePurchased del mismo recurso con otro eventId: falla siempre y acaba en la DLQ.
        UUID duplicateEvent = UUID.randomUUID();
        send(purchase(resource, duplicateEvent));

        Optional<String> inDlq = Optional.empty();
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        while (inDlq.isEmpty() && Instant.now().isBefore(deadline)) {
            inDlq = client.receiveMessage(r -> r.queueUrl(url(DLQ)).waitTimeSeconds(1)).join().messages().stream()
                    .map(m -> m.body()).filter(body -> body.contains(duplicateEvent.toString())).findFirst();
        }
        assertThat(inDlq).as("mensaje en la DLQ tras 3 intentos").isPresent();
    }

    private boolean waitUntilRegistered(UUID resource) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
        while (Instant.now().isBefore(deadline)) {
            try {
                queries.get(new ResourceId(resource), ADMIN);
                return true;
            } catch (RuntimeException notYet) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        return false;
    }

    /** El ejemplo del contrato para el recurso y el eventId dados. */
    private static String purchase(UUID resource, UUID eventId) {
        return Contracts.eventExample("VehiclePurchased")
                .replaceFirst("\"eventId\": \"[^\"]+\"", "\"eventId\": \"" + eventId + "\"")
                .replace(EXAMPLE_RESOURCE, resource.toString());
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
