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

/**
 * Fila de la tabla {@code reservation}. No sale del adaptador: el dominio no conoce JPA. Solo se usa
 * para leer; las escrituras son consultas explícitas en {@link ReservationJpaRepository}.
 */
@Entity
@Table(name = "reservation")
class ReservationEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "resource_id", nullable = false)
    private UUID resourceId;

    @Column(name = "zone_id", nullable = false, length = 64)
    private String zoneId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected ReservationEntity() {
    }

    UUID getId() { return id; }
    UUID getUserId() { return userId; }
    UUID getResourceId() { return resourceId; }
    String getZoneId() { return zoneId; }
    ReservationStatus getStatus() { return status; }
    Instant getCreatedAt() { return createdAt; }
    Instant getExpiresAt() { return expiresAt; }
    Instant getConfirmedAt() { return confirmedAt; }
    Instant getCancelledAt() { return cancelledAt; }
}
