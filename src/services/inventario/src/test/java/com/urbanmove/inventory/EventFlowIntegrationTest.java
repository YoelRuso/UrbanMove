package com.urbanmove.inventory;

import com.urbanmove.inventory.adapter.in.events.EventConsumer;
import com.urbanmove.inventory.adapter.in.events.UnsupportedEventException;
import com.urbanmove.inventory.application.AssetNotFoundException;
import com.urbanmove.inventory.application.DuplicateAssetException;
import com.urbanmove.inventory.application.port.in.AssetQueries;
import com.urbanmove.inventory.application.port.in.Requester;
import com.urbanmove.inventory.application.port.in.Role;
import com.urbanmove.inventory.contract.Contracts;
import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Alta de punta a punta dentro del servicio: mensaje con el sobre común, transacción, PostgreSQL y lectura.
 * Usa el ejemplo del contrato cambiando el recurso y el eventId.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EventFlowIntegrationTest {

    private static final Requester ADMIN = new Requester(UUID.randomUUID(), Set.of(Role.ADMIN));
    private static final String EXAMPLE_RESOURCE = "f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f";

    @Autowired
    EventConsumer consumer;

    @Autowired
    AssetQueries queries;

    @Autowired
    JdbcClient jdbc;

    private final UUID resource = UUID.randomUUID();

    /** El ejemplo del contrato para este recurso y con un eventId nuevo. */
    private String purchase() {
        String example = Contracts.eventExample("VehiclePurchased").replaceFirst("\"eventId\": \"[^\"]+\"",
                "\"eventId\": \"" + UUID.randomUUID() + "\"");
        assertThat(example).as("el ejemplo usa el recurso de siempre").contains(EXAMPLE_RESOURCE);
        return example.replace(EXAMPLE_RESOURCE, resource.toString());
    }

    @Test
    void aPurchaseRegistersTheAssetOnceEvenIfTheMessageIsRepeated() {
        String message = purchase();

        consumer.consume(message);
        consumer.consume(message);

        Asset asset = queries.get(new ResourceId(resource), ADMIN);
        assertThat(asset.model()).isEqualTo("S-200");
        assertThat(asset.administrativeStatus()).isEqualTo(AdministrativeStatus.ACTIVE);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM asset WHERE id = :id").param("id", resource)
                .query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void aSecondPurchaseOfTheSameResourceFailsAndLeavesNoTraceSoItCanBeInspected() {
        consumer.consume(purchase());
        String second = purchase();
        UUID secondId = UUID.fromString(second.replaceFirst("(?s).*\"eventId\": \"([^\"]+)\".*", "$1"));

        assertThatThrownBy(() -> consumer.consume(second)).isInstanceOf(DuplicateAssetException.class);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM processed_event WHERE event_id = :id").param("id", secondId)
                .query(Long.class).single()).as("rollback of processed_event").isZero();
    }

    @Test
    void unknownVersionsAndIgnoredEventsDoNotRegisterAnything() {
        assertThatThrownBy(() -> consumer.consume(purchase().replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")))
                .isInstanceOf(UnsupportedEventException.class);
        consumer.consume(Contracts.eventExample("VehicleReserved").replace(EXAMPLE_RESOURCE, resource.toString()));

        assertThatThrownBy(() -> queries.get(new ResourceId(resource), ADMIN))
                .isInstanceOf(AssetNotFoundException.class);
    }
}
