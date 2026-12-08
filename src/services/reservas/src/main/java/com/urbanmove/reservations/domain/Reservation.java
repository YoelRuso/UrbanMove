package com.urbanmove.reservations.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Agregado raíz. Java puro: sin Spring, JPA ni AWS.
 *
 * <p>Transiciones acordadas (docs/01-arquitectura/estado-y-reservas.md):
 * {@code CREATED} pasa a {@code CONFIRMED}, {@code CANCELLED}, {@code EXPIRED} o {@code USED};
 * {@code CONFIRMED}, a {@code CANCELLED} o {@code USED}. Una reserva {@code CREATED} vencida ya no se confirma ni se cancela: la expira el
 * proceso de expiración.
 */
public final class Reservation {

    private final ReservationId id;
    private final UserId userId;
    private final ResourceId resourceId;
    private final ZoneRef zone;
    private ReservationStatus status;
    private final Instant createdAt;
    private final Instant expiresAt;
    private Instant confirmedAt;
    private Instant cancelledAt;

    private Reservation(ReservationId id, UserId userId, ResourceId resourceId, ZoneRef zone,
                        ReservationStatus status, Instant createdAt, Instant expiresAt,
                        Instant confirmedAt, Instant cancelledAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.resourceId = Objects.requireNonNull(resourceId, "resourceId");
        this.zone = Objects.requireNonNull(zone, "zone");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.confirmedAt = confirmedAt;
        this.cancelledAt = cancelledAt;
    }

    /** Crea una reserva nueva en estado {@link ReservationStatus#CREATED}. */
    public static Reservation create(UserId userId, ResourceId resourceId, ZoneRef zone, Instant now,
                                     Duration validity) {
        return new Reservation(ReservationId.newId(), userId, resourceId, zone, ReservationStatus.CREATED,
                now, now.plus(validity), null, null);
    }

    /** Reconstruye una reserva ya guardada. Solo lo usan los adaptadores de persistencia. */
    public static Reservation restore(ReservationId id, UserId userId, ResourceId resourceId, ZoneRef zone,
                                      ReservationStatus status, Instant createdAt, Instant expiresAt,
                                      Instant confirmedAt, Instant cancelledAt) {
        return new Reservation(id, userId, resourceId, zone, status, createdAt, expiresAt, confirmedAt,
                cancelledAt);
    }

    public void confirm(Instant now) {
        if (status != ReservationStatus.CREATED || isOverdue(now)) {
            throw new InvalidTransitionException(id, status, ReservationStatus.CONFIRMED);
        }
        status = ReservationStatus.CONFIRMED;
        confirmedAt = now;
    }

    public void cancel(Instant now) {
        boolean cancellable = status == ReservationStatus.CONFIRMED
                || (status == ReservationStatus.CREATED && !isOverdue(now));
        if (!cancellable) {
            throw new InvalidTransitionException(id, status, ReservationStatus.CANCELLED);
        }
        status = ReservationStatus.CANCELLED;
        cancelledAt = now;
    }

    public void expire(Instant now) {
        if (status != ReservationStatus.CREATED || !isOverdue(now)) {
            throw new InvalidTransitionException(id, status, ReservationStatus.EXPIRED);
        }
        status = ReservationStatus.EXPIRED;
    }

    /**
     * Ha empezado el viaje. No mira {@code expiresAt}: si la reserva sigue activa, el recurso seguía
     * retenido para este usuario.
     */
    public void use() {
        if (!status.isActive()) {
            throw new InvalidTransitionException(id, status, ReservationStatus.USED);
        }
        status = ReservationStatus.USED;
    }

    /** Ha llegado {@code expiresAt}. Solo tiene efecto mientras la reserva está en {@code CREATED}. */
    public boolean isOverdue(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isOwnedBy(UserId user) {
        return userId.equals(user);
    }

    public ReservationId id() { return id; }
    public UserId userId() { return userId; }
    public ResourceId resourceId() { return resourceId; }
    public ZoneRef zone() { return zone; }
    public ReservationStatus status() { return status; }
    public Instant createdAt() { return createdAt; }
    public Instant expiresAt() { return expiresAt; }
    public Optional<Instant> confirmedAt() { return Optional.ofNullable(confirmedAt); }
    public Optional<Instant> cancelledAt() { return Optional.ofNullable(cancelledAt); }
}
