package com.urbanmove.reservations.application;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.application.port.out.IdempotencyKeys;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.application.port.out.ResourceAvailability;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationEvent;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Servicio de aplicación. Java puro: la transacción la pone {@code config.TransactionalReservationUseCases},
 * de forma que guardar la reserva y escribir el evento en el outbox ocurren juntos.
 *
 * <p>La doble reserva la impide el repositorio, que solo inserta si el recurso no tiene otra reserva
 * activa. Los cambios de estado son condicionales: si dos operaciones compiten (confirmar y expirar),
 * solo una se guarda y la otra recibe {@link ReservationConflictException}.
 *
 * <p>Crear es idempotente por usuario y {@code Idempotency-Key}: repetir la petición devuelve la misma reserva.
 */
public class ReservationService implements ReservationUseCases {

    /** Máximo de reservas que expira cada llamada; las que queden se expiran en la siguiente. */
    static final int EXPIRATION_BATCH_SIZE = 100;

    private final ReservationRepository reservations;
    private final ResourceGateway resources;
    private final EventPublisher events;
    private final IdempotencyKeys idempotencyKeys;
    private final Clock clock;
    private final Duration validity;

    public ReservationService(ReservationRepository reservations, ResourceGateway resources, EventPublisher events,
                              IdempotencyKeys idempotencyKeys, Clock clock, Duration validity) {
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.resources = Objects.requireNonNull(resources, "resources");
        this.events = Objects.requireNonNull(events, "events");
        this.idempotencyKeys = Objects.requireNonNull(idempotencyKeys, "idempotencyKeys");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.validity = Objects.requireNonNull(validity, "validity");
    }

    @Override
    public Reservation create(CreateReservationCommand command) {
        requireRole(command.requester(), Role.USER);
        var user = command.requester().userId();
        Optional<ReservationId> previous = idempotencyKeys.find(user, command.idempotencyKey());
        if (previous.isPresent()) {
            Reservation original = load(previous.get());
            if (!original.resourceId().equals(command.resourceId())) {
                throw new IdempotencyKeyConflictException("Idempotency-Key was used for another resource");
            }
            return original;
        }

        ResourceAvailability availability = resources.availabilityOf(command.resourceId())
                .filter(ResourceAvailability::reservable)
                .orElseThrow(() -> new ResourceUnavailableException(command.resourceId()));

        Instant now = clock.instant();
        Reservation reservation = Reservation.create(command.requester().userId(), command.resourceId(),
                availability.zone(), now, validity);
        if (!reservations.insertIfResourceFree(reservation)) {
            throw new ResourceUnavailableException(command.resourceId());
        }
        if (!idempotencyKeys.save(user, command.idempotencyKey(), reservation.id())) {
            // Otra petición con la misma clave terminó antes: se deshace esta y no se reserva dos veces.
            throw new IdempotencyKeyConflictException("Idempotency-Key is being used by another request");
        }
        events.publish(ReservationEvent.of(ReservationEvent.VEHICLE_RESERVED, reservation, now));
        return reservation;
    }

    @Override
    public Reservation get(ReservationId id, Requester requester) {
        Reservation reservation = load(id);
        boolean allowed = reservation.isOwnedBy(requester.userId())
                || requester.has(Role.ADMIN) || requester.has(Role.SYSTEM);
        if (!allowed) {
            throw new ReservationAccessDeniedException("Reservation belongs to another user");
        }
        return reservation;
    }

    @Override
    public PageResult<Reservation> list(Optional<ReservationStatus> status, PageQuery page, Requester requester) {
        if (requester.has(Role.ADMIN)) {
            return reservations.find(Optional.empty(), status, page);
        }
        requireRole(requester, Role.USER);
        return reservations.find(Optional.of(requester.userId()), status, page);
    }

    @Override
    public Reservation confirm(ReservationId id, Requester requester) {
        Reservation reservation = loadOwned(id, requester);
        ReservationStatus before = reservation.status();
        reservation.confirm(clock.instant());
        save(reservation, before);
        // Confirmar no emite evento: el catálogo no lo tiene y nadie lo consume (contratos-de-eventos.md).
        return reservation;
    }

    @Override
    public Reservation cancel(ReservationId id, Requester requester) {
        Reservation reservation = loadOwned(id, requester);
        ReservationStatus before = reservation.status();
        Instant now = clock.instant();
        reservation.cancel(now);
        save(reservation, before);
        events.publish(ReservationEvent.of(ReservationEvent.RESERVATION_CANCELLED, reservation, now));
        return reservation;
    }

    @Override
    public int expireDue(Requester requester) {
        requireRole(requester, Role.SYSTEM);
        Instant now = clock.instant();
        List<Reservation> due = reservations.findDueForExpiration(now, EXPIRATION_BATCH_SIZE);
        int expired = 0;
        for (Reservation reservation : due) {
            reservation.expire(now);
            // Si se confirmó o canceló justo antes, no se expira y se sigue con las demás.
            if (reservations.updateIfStatus(reservation, ReservationStatus.CREATED)) {
                events.publish(ReservationEvent.of(ReservationEvent.RESERVATION_EXPIRED, reservation, now));
                expired++;
            }
        }
        return expired;
    }

    private Reservation load(ReservationId id) {
        return reservations.findById(id).orElseThrow(() -> new ReservationNotFoundException(id));
    }

    private Reservation loadOwned(ReservationId id, Requester requester) {
        Reservation reservation = load(id);
        if (!reservation.isOwnedBy(requester.userId())) {
            throw new ReservationAccessDeniedException("Only the owner can change the reservation");
        }
        return reservation;
    }

    private void save(Reservation reservation, ReservationStatus expected) {
        if (!reservations.updateIfStatus(reservation, expected)) {
            throw new ReservationConflictException(reservation.id());
        }
    }

    private static void requireRole(Requester requester, Role role) {
        if (!requester.has(role)) {
            throw new ReservationAccessDeniedException("Role " + role + " is required");
        }
    }
}
