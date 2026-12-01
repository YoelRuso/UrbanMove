package com.urbanmove.reservations.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Agregado raíz. Java puro: sin Spring, JPA ni AWS.
 *
 * <p>Las transiciones de estado son provisionales hasta que se decidan los estados formales
 * (ficha de Reservas, §3).
 */
public final class Reservation {

    private final ReservationId id;
    private final UserId userId;
    private final ResourceId resourceId;
    private ReservationStatus status;
    private final Instant createdAt;
    private final Instant expiresAt;

    private Reservation(ReservationId id, UserId userId, ResourceId resourceId, ReservationStatus status,
                        Instant createdAt, Instant expiresAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.resourceId = Objects.requireNonNull(resourceId, "resourceId");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    }

    /** Crea una reserva nueva en estado {@link ReservationStatus#CREATED}. */
    public static Reservation create(UserId userId, ResourceId resourceId, Instant now, Duration validity) {
        return new Reservation(ReservationId.newId(), userId, resourceId, ReservationStatus.CREATED,
                now, now.plus(validity));
    }

    /** Reconstruye una reserva ya guardada. Solo lo usan los adaptadores de persistencia. */
    public static Reservation restore(ReservationId id, UserId userId, ResourceId resourceId,
                                      ReservationStatus status, Instant createdAt, Instant expiresAt) {
        return new Reservation(id, userId, resourceId, status, createdAt, expiresAt);
    }

    public void confirm(Instant now) {
        if (status != ReservationStatus.CREATED || isExpired(now)) {
            throw new InvalidTransitionException(id, status, ReservationStatus.CONFIRMED);
        }
        status = ReservationStatus.CONFIRMED;
    }

    public void cancel() {
        if (status != ReservationStatus.CREATED && status != ReservationStatus.CONFIRMED) {
            throw new InvalidTransitionException(id, status, ReservationStatus.CANCELLED);
        }
        status = ReservationStatus.CANCELLED;
    }

    public void expire(Instant now) {
        if (status != ReservationStatus.CREATED || !isExpired(now)) {
            throw new InvalidTransitionException(id, status, ReservationStatus.EXPIRED);
        }
        status = ReservationStatus.EXPIRED;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public ReservationId id() { return id; }
    public UserId userId() { return userId; }
    public ResourceId resourceId() { return resourceId; }
    public ReservationStatus status() { return status; }
    public Instant createdAt() { return createdAt; }
    public Instant expiresAt() { return expiresAt; }
}
