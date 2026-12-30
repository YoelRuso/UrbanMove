package com.urbanmove.incidents.config;

import com.urbanmove.incidents.application.port.in.IncidentUseCases;
import com.urbanmove.incidents.application.port.in.PageQuery;
import com.urbanmove.incidents.application.port.in.PageResult;
import com.urbanmove.incidents.application.port.in.ReportIncidentCommand;
import com.urbanmove.incidents.application.port.in.Requester;
import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.UUID;

/** La clave, la incidencia y el evento deben confirmarse en la misma transacción. */
class TransactionalIncidentUseCases implements IncidentUseCases {

    private final IncidentUseCases delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalIncidentUseCases(IncidentUseCases delegate, TransactionTemplate tx, TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public Incident report(ReportIncidentCommand command) {
        return tx.execute(status -> delegate.report(command));
    }

    @Override
    public Incident get(UUID id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public PageResult<Incident> list(Optional<IncidentStatus> status, Optional<UUID> resourceId, PageQuery page,
                                     Requester requester) {
        return readOnlyTx.execute(txStatus -> delegate.list(status, resourceId, page, requester));
    }

    @Override
    public Incident resolve(UUID id, String resolution, Requester requester) {
        return tx.execute(status -> delegate.resolve(id, resolution, requester));
    }
}
