package com.urbanmove.inventory.application;

import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.application.port.out.AssetRepository;
import com.urbanmove.inventory.application.port.out.ProcessedEvents;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Dobles en memoria de los puertos de salida, con el mismo orden y los mismos filtros que el adaptador JDBC. */
class InMemoryAssets implements AssetRepository, ProcessedEvents {

    private final Map<ResourceId, Asset> stored = new LinkedHashMap<>();
    private final Set<UUID> processed = new HashSet<>();

    @Override
    public Optional<Asset> findById(ResourceId id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public boolean insert(Asset asset) {
        return stored.putIfAbsent(asset.id(), asset) == null;
    }

    @Override
    public PageResult<Asset> find(AssetFilter filter, PageQuery page) {
        List<Asset> matching = stored.values().stream()
                .filter(a -> filter.type().map(a.type()::equals).orElse(true))
                .filter(a -> filter.status().map(a.administrativeStatus()::equals).orElse(true))
                .sorted(Comparator.comparing(Asset::purchasedAt).reversed()
                        .thenComparing(a -> a.id().value()))
                .toList();
        List<Asset> items = matching.stream().skip((long) page.page() * page.size()).limit(page.size()).toList();
        return new PageResult<>(items, page.page(), page.size(), matching.size());
    }

    @Override
    public boolean markProcessed(UUID eventId, String eventType, Instant at) {
        return processed.add(eventId);
    }
}
