package com.urbanmove.telemetry.adapter.out.persistence;

import com.urbanmove.telemetry.TestcontainersConfiguration;
import com.urbanmove.telemetry.application.port.in.PageQuery;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;
import com.urbanmove.telemetry.application.port.in.TelemetryQueries;
import com.urbanmove.telemetry.application.port.out.TelemetryRepository;
import com.urbanmove.telemetry.domain.model.Telemetry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TelemetryPersistenceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    @Autowired
    private TelemetryRepository repository;
    @Autowired
    private SpringDataTelemetryRepository entities;
    @Autowired
    private TelemetryEventHandler events;
    @Autowired
    private TelemetryQueries queries;

    @BeforeEach
    void clean() {
        entities.deleteAll();
    }

    @Test
    void savesAndUpdates() {
        UUID resource = UUID.randomUUID();
        Telemetry created = Telemetry.initialize(resource, UUID.randomUUID(), NOW);
        repository.save(created);

        repository.save(created.recharge(70, NOW.plusSeconds(1)));

        Telemetry found = repository.findByResourceId(resource).orElseThrow();
        assertThat(found.getBatteryPercent()).isEqualTo(70);
        assertThat(found.getLastCharged()).isEqualTo(NOW.plusSeconds(1));
        assertThat(found.getLastInspected()).isNull();
    }

    @Test
    void concurrentChangeIsRejected() {
        UUID resource = UUID.randomUUID();
        repository.save(Telemetry.initialize(resource, UUID.randomUUID(), NOW));
        TelemetryEntity first = entities.findById(resource).orElseThrow();
        TelemetryEntity second = entities.findById(resource).orElseThrow();

        first.update(first.toDomain().recharge(50, NOW.plusSeconds(1)));
        entities.save(first);
        second.update(second.toDomain().recharge(60, NOW.plusSeconds(2)));

        assertThatThrownBy(() -> entities.save(second)).isInstanceOf(OptimisticLockingFailureException.class);
    }

    @Test
    void repeatedRideIsStoredOnceAndListedAsLowBattery() {
        UUID resource = UUID.randomUUID();
        UUID zone = UUID.randomUUID();
        var command = new RegisterRideCommand(UUID.randomUUID(), resource, zone, zone, 4_800, NOW);

        assertThat(events.registerRide(command)).isTrue();
        assertThat(events.registerRide(command)).isFalse();
        repository.save(Telemetry.initialize(UUID.randomUUID(), zone, NOW));

        var page = queries.findLowBattery(new PageQuery(0, 20));
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.items()).singleElement()
                .satisfies(low -> assertThat(low.getBatteryPercent()).isEqualTo(20));
    }
}
