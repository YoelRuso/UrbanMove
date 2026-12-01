package com.urbanmove.reservations.application.port.in;

import com.urbanmove.reservations.domain.ReservationId;

/** Puerto de entrada: lo que los adaptadores de entrada (REST, SQS) pueden pedir a Reservas. */
public interface ReservationUseCases {

    ReservationId create(CreateReservationCommand command);

    void confirm(ReservationId id);

    void cancel(ReservationId id);

    void expire(ReservationId id);
}
