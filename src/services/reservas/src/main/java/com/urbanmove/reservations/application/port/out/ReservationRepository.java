package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;

import java.util.Optional;

/** Puerto de salida: dónde se guardan las reservas. */
public interface ReservationRepository {

    void save(Reservation reservation);

    Optional<Reservation> findById(ReservationId id);
}
