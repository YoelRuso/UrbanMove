package com.urbanmove.rides.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Agregado raíz. Java puro: sin Spring, JDBC ni AWS.
 *
 * <p>Un viaje empieza en {@link RideStatus#IN_PROGRESS} y solo pasa a {@link RideStatus#FINISHED}, una vez.
 * Al terminar se calculan la duración y el coste preliminar con la {@link Tariff}.
 */
public final class Ride {

    private final RideId id;
    private final UserId userId;
    private final ResourceId resourceId;
    private final ReservationId reservationId;
    private final ZoneId originZone;
    private final Instant startedAt;
    private RideStatus status;
    private ZoneId destinationZone;
    private Instant finishedAt;
    private Long durationSeconds;
    private Money preliminaryCost;

    private Ride(RideId id, UserId userId, ResourceId resourceId, ReservationId reservationId, ZoneId originZone,
                 Instant startedAt, RideStatus status, ZoneId destinationZone, Instant finishedAt,
                 Long durationSeconds, Money preliminaryCost) {
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.resourceId = Objects.requireNonNull(resourceId, "resourceId");
        this.reservationId = reservationId;
        this.originZone = Objects.requireNonNull(originZone, "originZone");
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt");
        this.status = Objects.requireNonNull(status, "status");
        this.destinationZone = destinationZone;
        this.finishedAt = finishedAt;
        this.durationSeconds = durationSeconds;
        this.preliminaryCost = preliminaryCost;
    }

    /** Empieza un viaje nuevo. {@code reservation} vacío si el viaje empieza sin reserva (§3.1). */
    public static Ride start(UserId userId, ResourceId resourceId, Optional<ReservationId> reservation,
                             ZoneId originZone, Instant now) {
        return new Ride(RideId.newId(), userId, resourceId, reservation.orElse(null), originZone, now,
                RideStatus.IN_PROGRESS, null, null, null, null);
    }

    /** Reconstruye un viaje ya guardado. Solo lo usan los adaptadores de persistencia. */
    public static Ride restore(RideId id, UserId userId, ResourceId resourceId, ReservationId reservationId,
                               ZoneId originZone, Instant startedAt, RideStatus status, ZoneId destinationZone,
                               Instant finishedAt, Long durationSeconds, Money preliminaryCost) {
        return new Ride(id, userId, resourceId, reservationId, originZone, startedAt, status, destinationZone,
                finishedAt, durationSeconds, preliminaryCost);
    }

    /** Termina el viaje en {@code destination}. La duración se cuenta en segundos enteros. */
    public void finish(ZoneId destination, Instant now, Tariff tariff) {
        Objects.requireNonNull(destination, "destination");
        if (status != RideStatus.IN_PROGRESS) {
            throw new InvalidTransitionException(id, status, RideStatus.FINISHED);
        }
        // Si el reloj de otra réplica va por detrás, la duración no puede salir negativa.
        Duration duration = now.isBefore(startedAt) ? Duration.ZERO : Duration.between(startedAt, now);
        status = RideStatus.FINISHED;
        destinationZone = destination;
        finishedAt = now;
        durationSeconds = duration.getSeconds();
        preliminaryCost = tariff.costOf(Duration.ofSeconds(durationSeconds));
    }

    public boolean isOwnedBy(UserId user) {
        return userId.equals(user);
    }

    public RideId id() { return id; }
    public UserId userId() { return userId; }
    public ResourceId resourceId() { return resourceId; }
    public Optional<ReservationId> reservationId() { return Optional.ofNullable(reservationId); }
    public ZoneId originZone() { return originZone; }
    public Instant startedAt() { return startedAt; }
    public RideStatus status() { return status; }
    public Optional<ZoneId> destinationZone() { return Optional.ofNullable(destinationZone); }
    public Optional<Instant> finishedAt() { return Optional.ofNullable(finishedAt); }
    public Optional<Long> durationSeconds() { return Optional.ofNullable(durationSeconds); }
    public Optional<Money> preliminaryCost() { return Optional.ofNullable(preliminaryCost); }
}
