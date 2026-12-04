package com.urbanmove.reservations.adapter.out.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Fila de la tabla {@code outbox}: un evento pendiente de enviar al bus, con el sobre común ya montado. */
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

    @Column(name = "correlation_id", nullable = false)
    private UUID correlationId;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    /** El mensaje completo tal como se publicará (sobre y payload). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String envelope;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected OutboxEntity() {
    }

    OutboxEntity(UUID id, String type, UUID reservationId, Instant occurredAt, UUID correlationId,
                 int schemaVersion, String envelope) {
        this.id = id;
        this.type = type;
        this.reservationId = reservationId;
        this.occurredAt = occurredAt;
        this.correlationId = correlationId;
        this.schemaVersion = schemaVersion;
        this.envelope = envelope;
    }

    UUID getId() { return id; }
    String getType() { return type; }
    UUID getReservationId() { return reservationId; }
    Instant getOccurredAt() { return occurredAt; }
    UUID getCorrelationId() { return correlationId; }
    int getSchemaVersion() { return schemaVersion; }
    String getEnvelope() { return envelope; }
    Instant getPublishedAt() { return publishedAt; }
}
