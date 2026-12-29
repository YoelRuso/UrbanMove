package com.urbanmove.availability.config;

import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.out.ResourceRepository;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ZoneId;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba que {@link AvailabilityMetrics} publica {@code resources_available} por zona y lo actualiza. */
class AvailabilityMetricsTest {

    @Test
    void refreshesAvailableResourcesPerZoneWithServiceTag() {
        ZoneId center = new ZoneId(UUID.randomUUID());
        ZoneId north = new ZoneId(UUID.randomUUID());
        StubResourceRepository repository = new StubResourceRepository();
        repository.counts.put(center, 2L);
        repository.counts.put(north, 1L);

        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        AvailabilityMetrics metrics = new AvailabilityMetrics(repository, registry);

        metrics.refresh();

        assertThat(registry.get("resources_available").tag("service", "disponibilidad")
                .tag("zone", center.value().toString()).gauge().value()).isEqualTo(2.0);
        assertThat(registry.get("resources_available").tag("service", "disponibilidad")
                .tag("zone", north.value().toString()).gauge().value()).isEqualTo(1.0);

        repository.counts.put(center, 0L);
        repository.counts.put(north, 2L);
        metrics.refresh();

        assertThat(registry.get("resources_available").tag("service", "disponibilidad")
                .tag("zone", center.value().toString()).gauge().value()).isZero();
        assertThat(registry.get("resources_available").tag("service", "disponibilidad")
                .tag("zone", north.value().toString()).gauge().value()).isEqualTo(2.0);

        repository.counts.remove(center);
        metrics.refresh();

        assertThat(registry.get("resources_available").tag("service", "disponibilidad")
                .tag("zone", center.value().toString()).gauge().value()).isZero();
    }

    private static final class StubResourceRepository implements ResourceRepository {

        private final Map<ZoneId, Long> counts = new LinkedHashMap<>();

        @Override
        public Optional<Resource> findById(ResourceId id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean insert(Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean updateIfUnchanged(Resource resource) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PageResult<Resource> findReservable(ReservableFilter filter, PageQuery page) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Map<ZoneId, Long> countAvailableByZone() {
            return counts;
        }
    }
}
