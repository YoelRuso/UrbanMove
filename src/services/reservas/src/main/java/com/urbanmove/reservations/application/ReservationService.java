package com.urbanmove.reservations.application;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationEvent;
import com.urbanmove.reservations.domain.ReservationId;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Servicio de aplicación. Java puro: la transacción la pone {@code config.TransactionalReservationUseCases},
 * de forma que guardar la reserva y escribir el evento en el outbox ocurren juntos.
 */
public class ReservationService implements ReservationUseCases {

    private final ReservationRepository reservations;
    private final ResourceGateway resources;
    private final EventPublisher events;
    private final Clock clock;
    private final Duration validity;

    public ReservationService(ReservationRepository reservations, ResourceGateway resources, EventPublisher events,
                              Clock clock, Duration validity) {
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.resources = Objects.requireNonNull(resources, "resources");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.validity = Objects.requireNonNull(validity, "validity");
    }

    @Override
    public ReservationId create(CreateReservationCommand command) {
        // PENDIENTE (ficha §7 y §9): mecanismo contra la doble reserva y qué hacer si Disponibilidad falla.
        if (!resources.acquire(command.resourceId())) {
            throw new ResourceUnavailableException(command.resourceId());
        }
        Instant now = clock.instant();
        Reservation reservation = Reservation.create(command.userId(), command.resourceId(), now, validity);
        reservations.save(reservation);
        events.publish(new ReservationEvent(ReservationEvent.VEHICLE_RESERVED, reservation.id(), now));
        return reservation.id();
    }

    @Override
    public void confirm(ReservationId id) {
        Reservation reservation = load(id);
        reservation.confirm(clock.instant());
        reservations.save(reservation);
        // PENDIENTE (ficha §5): decidir si la confirmación emite evento.
    }

    @Override
    public void cancel(ReservationId id) {
        Reservation reservation = load(id);
        reservation.cancel();
        reservations.save(reservation);
        resources.release(reservation.resourceId());
        events.publish(new ReservationEvent(ReservationEvent.RESERVATION_CANCELLED, id, clock.instant()));
    }

    @Override
    public void expire(ReservationId id) {
        Reservation reservation = load(id);
        reservation.expire(clock.instant());
        reservations.save(reservation);
        resources.release(reservation.resourceId());
        // PENDIENTE (ficha §5): decidir si ReservationExpired lo publica Reservas o la Lambda de expiración.
    }

    private Reservation load(ReservationId id) {
        return reservations.findById(id).orElseThrow(() -> new ReservationNotFoundException(id));
    }
}
