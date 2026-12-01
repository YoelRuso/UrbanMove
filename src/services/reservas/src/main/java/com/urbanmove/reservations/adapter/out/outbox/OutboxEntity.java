package com.urbanmove.reservations.adapter.out.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Fila de la tabla {@code outbox}: un evento pendiente de enviar al bus. */
@Entity
@Table(name = "outbox")
class OutboxEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 100)
    private String type;

    @Column(name = "reservation_id", nullable = false)
    private UUID reservationId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEntity() {
    }

    OutboxEntity(UUID id, String type, UUID reservationId, Instant occurredAt) {
        this.id = id;
        this.type = type;
        this.reservationId = reservationId;
        this.occurredAt = occurredAt;
    }

    UUID getId() { return id; }
    String getType() { return type; }
    UUID getReservationId() { return reservationId; }
    Instant getOccurredAt() { return occurredAt; }
    Instant getPublishedAt() { return publishedAt; }
}
