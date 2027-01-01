package com.urbanmove.availability.config;

import com.urbanmove.availability.application.AvailabilityService;
import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.application.port.in.EventOutcome;
import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.Requester;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.in.ResourceEvent;
import com.urbanmove.availability.application.port.in.ResourceEventHandler;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro y marcar el evento
 * como tratado y cambiar el estado se guardan juntos o no se guarda ninguno.
 */
class TransactionalAvailabilityUseCases implements AvailabilityQueries, ResourceEventHandler {

    private final AvailabilityService delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;
    private final AvailabilityMetrics metrics;

    TransactionalAvailabilityUseCases(AvailabilityService delegate, TransactionTemplate tx,
                                      TransactionTemplate readOnlyTx, AvailabilityMetrics metrics) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
        this.metrics = metrics;
    }

    @Override
    public PageResult<Resource> listReservable(ReservableFilter filter, PageQuery page, Requester requester) {
        return readOnlyTx.execute(status -> delegate.listReservable(filter, page, requester));
    }

    @Override
    public Resource get(ResourceId id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public EventOutcome handle(ResourceEvent event) {
        EventOutcome outcome = tx.execute(status -> delegate.handle(event));
        if (outcome == EventOutcome.APPLIED) {
            metrics.refresh();
        }
        return outcome;
    }
}
