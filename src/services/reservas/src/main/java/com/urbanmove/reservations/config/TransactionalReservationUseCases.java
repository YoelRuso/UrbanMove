package com.urbanmove.reservations.config;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.domain.ReservationId;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro y el estado de la
 * reserva y el outbox se guardan juntos o no se guarda ninguno.
 */
class TransactionalReservationUseCases implements ReservationUseCases {

    private final ReservationUseCases delegate;
    private final TransactionTemplate tx;

    TransactionalReservationUseCases(ReservationUseCases delegate, TransactionTemplate tx) {
        this.delegate = delegate;
        this.tx = tx;
    }

    @Override
    public ReservationId create(CreateReservationCommand command) {
        return tx.execute(status -> delegate.create(command));
    }

    @Override
    public void confirm(ReservationId id) {
        tx.executeWithoutResult(status -> delegate.confirm(id));
    }

    @Override
    public void cancel(ReservationId id) {
        tx.executeWithoutResult(status -> delegate.cancel(id));
    }

    @Override
    public void expire(ReservationId id) {
        tx.executeWithoutResult(status -> delegate.expire(id));
    }
}
