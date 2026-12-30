package com.urbanmove.telemetry.adapter.out.persistence;

import com.urbanmove.telemetry.application.port.in.PageQuery;
import com.urbanmove.telemetry.application.port.in.PageResult;
import com.urbanmove.telemetry.application.port.out.TelemetryRepository;
import com.urbanmove.telemetry.domain.model.Telemetry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
class JpaTelemetryAdapter implements TelemetryRepository {

    private final SpringDataTelemetryRepository entities;

    JpaTelemetryAdapter(SpringDataTelemetryRepository entities) {
        this.entities = entities;
    }

    @Override
    public Optional<Telemetry> findByResourceId(UUID resourceId) {
        return entities.findById(resourceId).map(TelemetryEntity::toDomain);
    }

    @Override
    public PageResult<Telemetry> findWithBatteryAtMost(int threshold, PageQuery page) {
        Page<TelemetryEntity> found = entities.findByBatteryPercentLessThanEqual(threshold,
                PageRequest.of(page.page(), page.size(), Sort.by("batteryPercent", "resourceId")));
        return new PageResult<>(found.map(TelemetryEntity::toDomain).getContent(), page.page(), page.size(),
                found.getTotalElements());
    }

    @Override
    public void save(Telemetry telemetry) {
        // Dentro de la transacción del caso de uso, findById devuelve la entidad ya leída, con su versión.
        TelemetryEntity entity = entities.findById(telemetry.getResourceId()).orElse(null);
        if (entity == null) {
            entity = TelemetryEntity.from(telemetry);
        } else {
            entity.update(telemetry);
        }
        entities.save(entity);
    }
}
