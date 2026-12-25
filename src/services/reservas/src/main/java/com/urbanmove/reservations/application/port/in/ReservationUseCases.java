package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;

import java.util.Optional;

/** Puerto de entrada: lo que los adaptadores de entrada (REST, SQS) pueden pedir a Reservas. */
public interface ReservationUseCases {

    /** Solo {@link Role#USER}. Comprueba en Disponibilidad que el recurso es reservable. */
    Reservation create(CreateReservationCommand command);

    /** El dueño, {@link Role#ADMIN} o {@link Role#SYSTEM}. */
    Reservation get(ReservationId id, Requester requester);

    /** {@link Role#ADMIN} ve todas; {@link Role#USER}, solo las suyas. */
    PageResult<Reservation> list(Optional<ReservationStatus> status, PageQuery page, Requester requester);

    /** Solo el dueño. */
    Reservation confirm(ReservationId id, Requester requester);

    /** Solo el dueño. */
    Reservation cancel(ReservationId id, Requester requester);

    /** Solo {@link Role#SYSTEM}. Expira las reservas vencidas y devuelve cuántas ha expirado. */
    int expireDue(Requester requester);
}
