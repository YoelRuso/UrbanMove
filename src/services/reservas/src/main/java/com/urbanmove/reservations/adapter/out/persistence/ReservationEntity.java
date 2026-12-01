package com.urbanmove.reservations.adapter.out.persistence;

import com.urbanmove.reservations.domain.ReservationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Fila de la tabla {@code reservation}. No sale del adaptador: el dominio no conoce JPA. */
@Entity
@Table(name = "reservation")
class ReservationEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected ReservationEntity() {
    }

    ReservationEntity(UUID id, UUID userId, UUID resourceId, ReservationStatus status,
                      Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.userId = userId;
        this.resourceId = resourceId;
        this.status = status;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    UUID getId() { return id; }
    UUID getUserId() { return userId; }
    UUID getResourceId() { return resourceId; }
    ReservationStatus getStatus() { return status; }
    Instant getCreatedAt() { return createdAt; }
    Instant getExpiresAt() { return expiresAt; }
}
