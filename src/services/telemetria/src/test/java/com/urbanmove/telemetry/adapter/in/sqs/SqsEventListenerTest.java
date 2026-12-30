package com.urbanmove.telemetry.adapter.in.sqs;

import com.urbanmove.telemetry.TestcontainersConfiguration;
import com.urbanmove.telemetry.application.exception.TelemetryNotFoundException;
import com.urbanmove.telemetry.application.port.in.TelemetryQueries;
import com.urbanmove.telemetry.contract.Contracts;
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

    private static final String VIAJES_QUEUE = "telemetria-viajes-queue";
    private static final String ADQUISICIONES_QUEUE = "telemetria-adquisiciones-queue";
    private static final String MAINTENANCE_QUEUE = "telemetria-mantenimiento-queue";
    private static final String DLQ = "telemetria-test-dlq";
    private static final String EXAMPLE_RESOURCE = "f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f";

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
        createQueue(VIAJES_QUEUE, withDlq);
        createQueue(MAINTENANCE_QUEUE, withDlq);
        createQueue(ADQUISICIONES_QUEUE, withDlq);

        registry.add("urbanmove.events.sqs.enabled", () -> "true");
        registry.add("urbanmove.events.sqs.queues", () -> String.join(",", ADQUISICIONES_QUEUE, VIAJES_QUEUE, MAINTENANCE_QUEUE));
        registry.add("spring.cloud.aws.sqs.endpoint", () -> endpoint);
        registry.add("spring.cloud.aws.region.static", () -> "us-east-1");
        registry.add("spring.cloud.aws.credentials.access-key", () -> "test");
        registry.add("spring.cloud.aws.credentials.secret-key", () -> "test");
    }

    @Autowired
    TelemetryQueries queries;

    private final UUID resource = UUID.randomUUID();

    @Test
    void appliesEventsFromSeveralQueuesInRawAndSnsFormatOnlyOnce() {
        send(ADQUISICIONES_QUEUE, event("VehiclePurchased"));
        assertThat(waitFor(this::uses, 0)).isTrue();

        String ride = event("RideFinished");
        String snsNotification = JsonMapper.builder().build().writeValueAsString(Map.of(
                "Type", "Notification",
                "MessageId", UUID.randomUUID().toString(),
                "TopicArn", "arn:aws:sns:us-east-1:000000000000:urbanmove-viajes-events",
                "Message", ride));
        send(VIAJES_QUEUE, snsNotification);
        send(VIAJES_QUEUE, ride);
        send(VIAJES_QUEUE, event("RideFinished"));

        // Dos viajes distintos de 12 minutos y una entrega repetida del primero.
        assertThat(waitFor(this::uses, 2)).isTrue();
        assertThat(queries.get(resource).getBatteryPercent()).isEqualTo(76);
    }

    @Test
    void aMessageThatKeepsFailingEndsInTheDlq() {
        send(MAINTENANCE_QUEUE, event("MaintenanceTaskFinished"));

        Optional<String> inDlq = Optional.empty();
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        while (inDlq.isEmpty() && Instant.now().isBefore(deadline)) {
            inDlq = client.receiveMessage(r -> r.queueUrl(url(DLQ)).waitTimeSeconds(1)).join().messages().stream()
                    .map(m -> m.body()).filter(body -> body.contains(resource.toString())).findFirst();
        }
        assertThat(inDlq).as("mensaje en la DLQ tras 3 intentos").isPresent();
    }

    private Optional<Integer> uses() {
        try {
            return Optional.of(queries.get(resource).getUsesSinceLastInspection());
        } catch (TelemetryNotFoundException notYet) {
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
