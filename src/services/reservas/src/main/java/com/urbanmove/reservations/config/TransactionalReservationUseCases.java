package com.urbanmove.reservations.config;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro y el estado de la
 * reserva y el outbox se guardan juntos o no se guarda ninguno.
 */
class TransactionalReservationUseCases implements ReservationUseCases {

    private final ReservationUseCases delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalReservationUseCases(ReservationUseCases delegate, TransactionTemplate tx,
                                     TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public Reservation create(CreateReservationCommand command) {
        return tx.execute(status -> delegate.create(command));
    }

    @Override
    public Reservation get(ReservationId id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public PageResult<Reservation> list(Optional<ReservationStatus> filter, PageQuery page, Requester requester) {
        return readOnlyTx.execute(status -> delegate.list(filter, page, requester));
    }

    @Override
    public Reservation confirm(ReservationId id, Requester requester) {
        return tx.execute(status -> delegate.confirm(id, requester));
    }

    @Override
    public Reservation cancel(ReservationId id, Requester requester) {
        return tx.execute(status -> delegate.cancel(id, requester));
    }

    @Override
    public int expireDue(Requester requester) {
        Integer expired = tx.execute(status -> delegate.expireDue(requester));
        return expired == null ? 0 : expired;
    }
}
