package com.urbanmove.acquisitions.config;

import com.urbanmove.acquisitions.application.port.in.AcquisitionUseCases;
import com.urbanmove.acquisitions.application.port.in.PageQuery;
import com.urbanmove.acquisitions.application.port.in.PageResult;
import com.urbanmove.acquisitions.application.port.in.RegisterAcquisitionCommand;
import com.urbanmove.acquisitions.application.port.in.Requester;
import com.urbanmove.acquisitions.domain.Acquisition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro, y la compra, sus recursos
 * y sus eventos en el outbox se guardan juntos o no se guarda nada.
 */
class TransactionalAcquisitionUseCases implements AcquisitionUseCases {

    private final AcquisitionUseCases delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalAcquisitionUseCases(AcquisitionUseCases delegate, TransactionTemplate tx,
                                     TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public Acquisition register(RegisterAcquisitionCommand command) {
        return tx.execute(status -> delegate.register(command));
    }

    @Override
    public Acquisition get(UUID id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public PageResult<Acquisition> list(PageQuery page, Requester requester) {
        return readOnlyTx.execute(status -> delegate.list(page, requester));
    }
}
