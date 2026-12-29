package com.urbanmove.reservations.application.port.out;

import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.UserId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Puerto de salida: dónde se guardan las reservas. */
public interface ReservationRepository {

    /**
     * Guarda una reserva nueva si el recurso no tiene ya otra activa. La comprobación la hace el
     * almacenamiento de forma atómica, para que dos peticiones a la vez no reserven el mismo recurso.
     *
     * @return {@code false} si el recurso ya tenía una reserva activa y no se ha guardado nada
     */
    boolean insertIfResourceFree(Reservation reservation);

    /**
     * Guarda el nuevo estado de la reserva solo si en el almacenamiento sigue en {@code expected}.
     *
     * @return {@code false} si otra operación cambió la reserva antes y no se ha guardado nada
     */
    boolean updateIfStatus(Reservation reservation, ReservationStatus expected);

    Optional<Reservation> findById(ReservationId id);

    /** Filtro opcional por usuario y estado, de la más reciente a la más antigua. */
    PageResult<Reservation> find(Optional<UserId> user, Optional<ReservationStatus> status, PageQuery page);

    /** Reservas en {@code CREATED} con {@code expiresAt <= now}, las más antiguas primero. */
    List<Reservation> findDueForExpiration(Instant now, int limit);
}
