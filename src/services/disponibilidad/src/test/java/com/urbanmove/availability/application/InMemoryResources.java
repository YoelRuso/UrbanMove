package com.urbanmove.availability.application;

import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.out.ProcessedEvents;
import com.urbanmove.availability.application.port.out.ResourceRepository;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ZoneId;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Dobles en memoria de los puertos de salida, con la misma semántica de versión que el adaptador JDBC. */
class InMemoryResources implements ResourceRepository, ProcessedEvents {

    private final Map<ResourceId, Resource> stored = new LinkedHashMap<>();
    private final Set<UUID> processed = new HashSet<>();
    /** Si es true, la próxima actualización falla como si otro evento hubiera cambiado el recurso. */
    boolean simulateConcurrentChange;

    @Override
    public Optional<Resource> findById(ResourceId id) {
        // Devuelve una copia, como haría una lectura de la base de datos.
        return Optional.ofNullable(stored.get(id)).map(InMemoryResources::copy);
    }

    @Override
    public boolean insert(Resource resource) {
        return stored.putIfAbsent(resource.id(), copy(resource)) == null;
    }

    @Override
    public boolean updateIfUnchanged(Resource resource) {
        Resource current = stored.get(resource.id());
        if (simulateConcurrentChange || current == null || current.version() != resource.version()) {
            return false;
        }
        stored.put(resource.id(), Resource.restore(resource.id(), resource.type(), resource.zone(), resource.state(),
                resource.version() + 1, resource.updatedAt(), resource.lowBatteryAt().orElse(null)));
        return true;
    }

    @Override
    public PageResult<Resource> findReservable(ReservableFilter filter, PageQuery page) {
        List<Resource> matching = stored.values().stream()
                .filter(Resource::isReservable)
                .filter(r -> filter.zone().map(r.zone()::equals).orElse(true))
                .filter(r -> filter.type().map(r.type()::equals).orElse(true))
                .sorted(Comparator.comparing(r -> r.id().value()))
                .toList();
        List<Resource> items = matching.stream().skip((long) page.page() * page.size()).limit(page.size()).toList();
        return new PageResult<>(items, page.page(), page.size(), matching.size());
    }

    @Override
    public Map<ZoneId, Long> countAvailableByZone() {
        Map<ZoneId, Long> counts = new LinkedHashMap<>();
        for (Resource resource : stored.values()) {
            counts.merge(resource.zone(), resource.isReservable() ? 1L : 0L, Long::sum);
        }
        return counts;
    }

    @Override
    public boolean markProcessed(UUID eventId, String eventType, Instant at) {
        return processed.add(eventId);
    }

    boolean wasProcessed(UUID eventId) {
        return processed.contains(eventId);
    }

    private static Resource copy(Resource r) {
        return Resource.restore(r.id(), r.type(), r.zone(), r.state(), r.version(), r.updatedAt(),
                r.lowBatteryAt().orElse(null));
    }
}
