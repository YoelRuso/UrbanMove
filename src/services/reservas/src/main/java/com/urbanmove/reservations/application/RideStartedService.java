package com.urbanmove.reservations.application;

import com.urbanmove.reservations.application.port.in.RideEventHandler;
import com.urbanmove.reservations.application.port.out.ProcessedEvents;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

/**
 * Java puro: la transacción la pone {@code config}, de modo que marcar el evento y cambiar el estado se
 * guardan juntos o no se guarda ninguno. No publica ningún evento: el catálogo no tiene uno para
 * {@code USED}.
 */
public class RideStartedService implements RideEventHandler {

    private final ReservationRepository reservations;
    private final ProcessedEvents processedEvents;
    private final Clock clock;

    public RideStartedService(ReservationRepository reservations, ProcessedEvents processedEvents, Clock clock) {
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.processedEvents = Objects.requireNonNull(processedEvents, "processedEvents");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public boolean rideStarted(UUID eventId, ReservationId id, ResourceId resource) {
        if (!processedEvents.markProcessed(eventId, "RideStarted", clock.instant())) {
            return false;
        }
        Reservation reservation = reservations.findById(id)
                .orElseThrow(() -> new ReservationNotFoundException(id));
        if (!reservation.resourceId().equals(resource)) {
            throw new ReservationConflictException(id);
        }
        ReservationStatus before = reservation.status();
        reservation.use();
        if (!reservations.updateIfStatus(reservation, before)) {
            // Cambió a la vez (p. ej. la expiración): se deshace todo y el mensaje se reintenta.
            throw new ReservationConflictException(id);
        }
        return true;
    }
}
