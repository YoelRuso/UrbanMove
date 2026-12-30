package com.urbanmove.maintenance.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Recarga, reparación o revisión dentro de una orden. Sin {@code finishedAt} está en curso. */
public record MaintenanceTask(UUID id, MaintenanceType type, UserId performedBy, Instant startedAt,
                              Optional<Instant> finishedAt, Optional<String> notes) {

    public MaintenanceTask {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(performedBy, "performedBy");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(finishedAt, "finishedAt");
        Objects.requireNonNull(notes, "notes");
    }

    static MaintenanceTask start(MaintenanceType type, UserId performedBy, Instant now) {
        return new MaintenanceTask(UUID.randomUUID(), type, performedBy, now, Optional.empty(), Optional.empty());
    }

    public boolean isRunning() {
        return finishedAt.isEmpty();
    }

    MaintenanceTask finish(Optional<String> finalNotes, Instant now) {
        return new MaintenanceTask(id, type, performedBy, startedAt, Optional.of(now), finalNotes);
    }
}
