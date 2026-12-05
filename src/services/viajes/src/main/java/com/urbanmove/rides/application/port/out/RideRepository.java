package com.urbanmove.rides.application.port.out;

import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.UserId;

import java.util.Optional;

/** Puerto de salida: dónde se guardan los viajes. */
public interface RideRepository {

    /**
     * Guarda un viaje nuevo. Devuelve {@code false}, sin guardarlo, si el recurso ya tiene un viaje en curso o
     * si la reserva ya se usó en otro viaje.
     */
    boolean insertIfFree(Ride ride);

    /** Hay un viaje, en curso o terminado, que empezó con esta reserva. */
    boolean existsForReservation(ReservationId reservation);

    Optional<Ride> findById(RideId id);

    /** Guarda el viaje solo si sigue en {@code expected}. Devuelve {@code false} si otro lo cambió antes. */
    boolean updateIfStatus(Ride ride, RideStatus expected);

    /** Viajes de un usuario (o de todos, si {@code user} está vacío), del más reciente al más antiguo. */
    PageResult<Ride> find(Optional<UserId> user, Optional<RideStatus> status, PageQuery page);
}
