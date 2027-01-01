package com.urbanmove.availability.adapter.out.persistence;

import com.urbanmove.availability.TestcontainersConfiguration;
import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.out.ProcessedEvents;
import com.urbanmove.availability.application.port.out.ResourceRepository;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceState;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba los adaptadores JDBC contra PostgreSQL real (Testcontainers) con el esquema de Flyway. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ResourceJdbcAdapterTest {

    @Autowired
    ResourceRepository repository;

    @Autowired
    ProcessedEvents processedEvents;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

    private Resource purchased(ResourceType type, ZoneId zone) {
        Resource resource = Resource.purchased(new ResourceId(UUID.randomUUID()), type, zone, now);
        assertThat(repository.insert(resource)).isTrue();
        return resource;
    }

    @Test
    void savesLoadsAndUpdatesOnlyIfTheVersionIsUnchanged() {
        Resource resource = purchased(ResourceType.SCOOTER, new ZoneId(UUID.randomUUID()));
        assertThat(repository.insert(resource)).as("same id twice").isFalse();

        Resource loaded = repository.findById(resource.id()).orElseThrow();
        assertThat(loaded.state()).isEqualTo(ResourceState.AVAILABLE);
        assertThat(loaded.type()).isEqualTo(ResourceType.SCOOTER);
        assertThat(loaded.updatedAt()).isEqualTo(now);

        loaded.startRide(now.plusSeconds(1));
        assertThat(repository.updateIfUnchanged(loaded)).isTrue();
        // Otra copia leída antes del cambio ya no puede guardarse: perdería la actualización anterior.
        Resource stale = Resource.restore(resource.id(), resource.type(), resource.zone(), ResourceState.AVAILABLE,
                0, now, null);
        stale.reserve(now.plusSeconds(2));
        assertThat(repository.updateIfUnchanged(stale)).isFalse();

        Resource reloaded = repository.findById(resource.id()).orElseThrow();
        assertThat(reloaded.state()).isEqualTo(ResourceState.IN_USE);
        assertThat(reloaded.version()).isEqualTo(1);
    }

    @Test
    void listsReservableResourcesWithFiltersAndPages() {
        ZoneId zone = new ZoneId(UUID.randomUUID());
        Resource first = purchased(ResourceType.BIKE, zone);
        Resource second = purchased(ResourceType.BIKE, zone);
        purchased(ResourceType.SCOOTER, zone);
        Resource reserved = purchased(ResourceType.BIKE, zone);
        Resource loaded = repository.findById(reserved.id()).orElseThrow();
        loaded.reserve(now);
        repository.updateIfUnchanged(loaded);

        ReservableFilter bikesInZone = new ReservableFilter(Optional.of(zone), Optional.of(ResourceType.BIKE));
        PageResult<Resource> page0 = repository.findReservable(bikesInZone, new PageQuery(0, 1));
        PageResult<Resource> page1 = repository.findReservable(bikesInZone, new PageQuery(1, 1));

        assertThat(page0.total()).isEqualTo(2);
        assertThat(page0.items()).hasSize(1);
        assertThat(page0.items().getFirst().id()).isNotEqualTo(page1.items().getFirst().id());
        assertThat(java.util.List.of(page0.items().getFirst().id(), page1.items().getFirst().id()))
                .containsExactlyInAnyOrder(first.id(), second.id());

        PageResult<Resource> allInZone = repository.findReservable(
                new ReservableFilter(Optional.of(zone), Optional.empty()), new PageQuery(0, 20));
        assertThat(allInZone.total()).isEqualTo(3);
        assertThat(repository.findReservable(ReservableFilter.none(), new PageQuery(0, 100)).total())
                .isGreaterThanOrEqualTo(3);
    }

    @Test
    void marksAnEventAsProcessedOnlyOnce() {
        UUID eventId = UUID.randomUUID();

        assertThat(processedEvents.markProcessed(eventId, "VehicleReserved", now)).isTrue();
        assertThat(processedEvents.markProcessed(eventId, "VehicleReserved", now)).isFalse();
    }
}
