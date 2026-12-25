package com.urbanmove.rides.application;

import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.application.port.in.Requester;
import com.urbanmove.rides.application.port.in.RideUseCases;
import com.urbanmove.rides.application.port.in.Role;
import com.urbanmove.rides.application.port.in.StartRideCommand;
import com.urbanmove.rides.application.port.out.AvailabilityGateway;
import com.urbanmove.rides.application.port.out.EventPublisher;
import com.urbanmove.rides.application.port.out.IdempotencyKeys;
import com.urbanmove.rides.application.port.out.ReservationGateway;
import com.urbanmove.rides.application.port.out.ReservationSnapshot;
import com.urbanmove.rides.application.port.out.ResourceAvailability;
import com.urbanmove.rides.application.port.out.RideRepository;
import com.urbanmove.rides.application.port.out.ZoneGateway;
import com.urbanmove.rides.application.port.out.ZoneInfo;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideEvent;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.Tariff;
import com.urbanmove.rides.domain.ZoneId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Servicio de aplicación. Java puro: la transacción la pone {@code config.TransactionalRideUseCases}, de
 * forma que guardar el viaje y escribir el evento en el outbox ocurren juntos.
 *
 * <ul>
 *   <li>Iniciar con reserva consulta Reservas (dueño, recurso y estado); sin reserva, consulta Disponibilidad.
 *       La zona de origen sale de una u otra respuesta.</li>
 *   <li>La base impide dos viajes en curso con el mismo recurso y usar dos veces la misma reserva.</li>
 *   <li>Finalizar solo consulta Zonas para validar el destino. Disponibilidad, Historial y analítica se
 *       enteran por {@code RideFinished} (degradación funcional acordada).</li>
 *   <li>Iniciar es idempotente por usuario e {@code Idempotency-Key}.</li>
 * </ul>
 */
public class RideService implements RideUseCases {

    private final RideRepository rides;
    private final IdempotencyKeys idempotencyKeys;
    private final EventPublisher events;
    private final ReservationGateway reservations;
    private final AvailabilityGateway availability;
    private final ZoneGateway zones;
    private final Tariff tariff;
    private final Clock clock;

    public RideService(RideRepository rides, IdempotencyKeys idempotencyKeys, EventPublisher events,
                       ReservationGateway reservations, AvailabilityGateway availability, ZoneGateway zones,
                       Tariff tariff, Clock clock) {
        this.rides = Objects.requireNonNull(rides, "rides");
        this.idempotencyKeys = Objects.requireNonNull(idempotencyKeys, "idempotencyKeys");
        this.events = Objects.requireNonNull(events, "events");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.availability = Objects.requireNonNull(availability, "availability");
        this.zones = Objects.requireNonNull(zones, "zones");
        this.tariff = Objects.requireNonNull(tariff, "tariff");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Ride start(StartRideCommand command) {
        Requester requester = command.requester();
        requireRole(requester, Role.USER);
        Optional<RideId> previous = idempotencyKeys.find(requester.userId(), command.idempotencyKey());
        if (previous.isPresent()) {
            Ride original = load(previous.get());
            if (!original.resourceId().equals(command.resourceId())) {
                throw new IdempotencyKeyConflictException("Idempotency-Key was used for another resource");
            }
            return original;
        }

        Instant now = clock.instant();
        ZoneId origin = command.reservationId()
                .map(reservation -> originFromReservation(reservation, command, now))
                .orElseGet(() -> originFromAvailability(command));

        Ride ride = Ride.start(requester.userId(), command.resourceId(), command.reservationId(), origin, now);
        if (!rides.insertIfFree(ride)) {
            if (command.reservationId().filter(rides::existsForReservation).isPresent()) {
                throw new ReservationNotActiveException("Reservation was already used in another ride");
            }
            throw new ResourceUnavailableException("Resource already has a ride in progress");
        }
        if (!idempotencyKeys.save(requester.userId(), command.idempotencyKey(), ride.id())) {
            // Otra petición con la misma clave terminó antes: se deshace esta y no se inician dos viajes.
            throw new IdempotencyKeyConflictException("Idempotency-Key is being used by another request");
        }
        events.publish(RideEvent.started(ride));
        return ride;
    }

    @Override
    public Ride finish(RideId id, ZoneId destination, Requester requester) {
        Ride ride = load(id);
        if (!ride.isOwnedBy(requester.userId())) {
            throw new RideAccessDeniedException("Only the owner can finish the ride");
        }
        if (ride.status() != RideStatus.IN_PROGRESS) {
            // Antes de llamar a Zonas: un viaje terminado da 409 aunque Zonas no responda.
            throw new RideConflictException("Ride " + id.value() + " is already " + ride.status());
        }
        boolean allowed = zones.find(destination).map(ZoneInfo::parkingAllowed).orElse(false);
        if (!allowed) {
            throw new ZoneNotAllowedException("Resources cannot be left in zone " + destination.value());
        }
        ride.finish(destination, clock.instant(), tariff);
        if (!rides.updateIfStatus(ride, RideStatus.IN_PROGRESS)) {
            throw new RideConflictException("Ride " + id.value() + " was finished by another request");
        }
        events.publish(RideEvent.finished(ride));
        return ride;
    }

    @Override
    public Ride get(RideId id, Requester requester) {
        Ride ride = load(id);
        if (!ride.isOwnedBy(requester.userId()) && !requester.has(Role.ADMIN)) {
            throw new RideAccessDeniedException("Ride belongs to another user");
        }
        return ride;
    }

    @Override
    public PageResult<Ride> list(Optional<RideStatus> status, PageQuery page, Requester requester) {
        if (requester.has(Role.ADMIN)) {
            return rides.find(Optional.empty(), status, page);
        }
        requireRole(requester, Role.USER);
        return rides.find(Optional.of(requester.userId()), status, page);
    }

    private ZoneId originFromReservation(ReservationId id, StartRideCommand command, Instant now) {
        ReservationSnapshot reservation = reservations.find(id)
                .orElseThrow(() -> new ReservationNotFoundException("Reservation " + id.value() + " not found"));
        if (!reservation.userId().equals(command.requester().userId())) {
            throw new RideAccessDeniedException("Reservation belongs to another user");
        }
        if (!reservation.resourceId().equals(command.resourceId())) {
            throw new ReservationResourceMismatchException("Reservation is for another resource");
        }
        if (!reservation.isActiveAt(now)) {
            throw new ReservationNotActiveException("Reservation is " + reservation.state());
        }
        return reservation.zone();
    }

    private ZoneId originFromAvailability(StartRideCommand command) {
        ResourceAvailability resource = availability.availabilityOf(command.resourceId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Resource " + command.resourceId().value() + " not found"));
        if (!resource.reservable()) {
            throw new ResourceUnavailableException("Resource is not available");
        }
        return resource.zone();
    }

    private Ride load(RideId id) {
        return rides.findById(id).orElseThrow(() -> new RideNotFoundException("Ride " + id.value() + " not found"));
    }

    private static void requireRole(Requester requester, Role role) {
        if (!requester.has(role)) {
            throw new RideAccessDeniedException("Role " + role + " is required");
        }
    }
}
