package com.urbanmove.availability.adapter.in.sqs;

import com.urbanmove.availability.TestcontainersConfiguration;
import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.application.port.in.Requester;
import com.urbanmove.availability.application.port.in.Role;
import com.urbanmove.availability.contract.Contracts;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceState;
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
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba el listener contra un SQS real: ElasticMQ, compatible con la API de SQS y sin token, para que
 * también corra en la CI. Comprueba la lectura de varias colas, los dos formatos de SNS y que un mensaje
 * que falla acaba en la DLQ tras tres intentos.
 */
// DirtiesContext cierra el listener al acabar, para que no siga leyendo de ElasticMQ en otros tests.
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@DirtiesContext
class SqsEventListenerTest {

    private static final String RESERVAS_QUEUE = "disponibilidad-reservas-queue";
    private static final String ADQUISICIONES_QUEUE = "disponibilidad-adquisiciones-queue";
    private static final String DLQ = "disponibilidad-test-dlq";
    private static final String EXAMPLE_RESOURCE = "f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f";
    private static final Requester SYSTEM = new Requester(UUID.randomUUID(), Set.of(Role.SYSTEM));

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
        String dlqArn = createQueue(DLQ, Map.of()).arn();
        // Visibilidad de 1 s para que los reintentos del test sean rápidos; los 3 intentos son los acordados.
        Map<QueueAttributeName, String> withDlq = Map.of(
                QueueAttributeName.VISIBILITY_TIMEOUT, "1",
                QueueAttributeName.REDRIVE_POLICY,
                "{\"deadLetterTargetArn\":\"" + dlqArn + "\",\"maxReceiveCount\":\"3\"}");
        createQueue(RESERVAS_QUEUE, withDlq);
        createQueue(ADQUISICIONES_QUEUE, withDlq);

        registry.add("urbanmove.events.sqs.enabled", () -> "true");
        registry.add("urbanmove.events.sqs.queues", () -> RESERVAS_QUEUE + "," + ADQUISICIONES_QUEUE);
        registry.add("spring.cloud.aws.sqs.endpoint", () -> endpoint);
        registry.add("spring.cloud.aws.region.static", () -> "us-east-1");
        registry.add("spring.cloud.aws.credentials.access-key", () -> "test");
        registry.add("spring.cloud.aws.credentials.secret-key", () -> "test");
    }

    @Autowired
    AvailabilityQueries queries;

    private final UUID resource = UUID.randomUUID();

    @Test
    void appliesEventsFromSeveralQueuesInRawAndSnsFormat() {
        send(ADQUISICIONES_QUEUE, event("VehiclePurchased"));
        assertThat(waitFor(() -> state(), ResourceState.AVAILABLE)).isTrue();

        String snsNotification = JsonMapper.builder().build().writeValueAsString(Map.of(
                "Type", "Notification",
                "MessageId", UUID.randomUUID().toString(),
                "TopicArn", "arn:aws:sns:us-east-1:000000000000:urbanmove-reservas-events",
                "Message", event("VehicleReserved")));
        send(RESERVAS_QUEUE, snsNotification);

        assertThat(waitFor(() -> state(), ResourceState.RESERVED)).isTrue();
    }

    @Test
    void aMessageThatKeepsFailingEndsInTheDlq() {
        String reservedForUnknownResource = event("VehicleReserved");
        send(RESERVAS_QUEUE, reservedForUnknownResource);

        Optional<String> inDlq = Optional.empty();
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        while (inDlq.isEmpty() && Instant.now().isBefore(deadline)) {
            inDlq = client.receiveMessage(r -> r.queueUrl(url(DLQ)).waitTimeSeconds(1)).join().messages().stream()
                    .map(m -> m.body()).filter(body -> body.contains(resource.toString())).findFirst();
        }
        assertThat(inDlq).as("mensaje en la DLQ tras 3 intentos").isPresent();
    }

    private Optional<ResourceState> state() {
        try {
            return Optional.of(queries.get(new ResourceId(resource), SYSTEM).state());
        } catch (RuntimeException notYet) {
            return Optional.empty();
        }
    }

    private static <T> boolean waitFor(Supplier<Optional<T>> actual, T expected) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
        while (Instant.now().isBefore(deadline)) {
            if (actual.get().filter(expected::equals).isPresent()) {
                return true;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    /** El ejemplo del contrato para el recurso del test y con un eventId nuevo. */
    private String event(String eventType) {
        return Contracts.eventExample(eventType)
                .replaceFirst("\"eventId\": \"[^\"]+\"", "\"eventId\": \"" + UUID.randomUUID() + "\"")
                .replace(EXAMPLE_RESOURCE, resource.toString());
    }

    private static void send(String queue, String body) {
        client.sendMessage(r -> r.queueUrl(url(queue)).messageBody(body)).join();
    }

    private static String url(String queue) {
        return client.getQueueUrl(r -> r.queueName(queue)).join().queueUrl();
    }

    private record Created(String url, String arn) {
    }

    private static Created createQueue(String name, Map<QueueAttributeName, String> attributes) {
        String url = client.createQueue(r -> r.queueName(name).attributes(attributes)).join().queueUrl();
        String arn = client.getQueueAttributes(r -> r.queueUrl(url).attributeNames(QueueAttributeName.QUEUE_ARN))
                .join().attributes().get(QueueAttributeName.QUEUE_ARN);
        return new Created(url, arn);
    }
}
