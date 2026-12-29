package com.urbanmove.relocation.config;

import com.urbanmove.relocation.application.RelocationService;
import com.urbanmove.relocation.application.port.in.CreateOrderCommand;
import com.urbanmove.relocation.application.port.in.DemandHotspotDetected;
import com.urbanmove.relocation.application.port.in.DemandHotspotHandler;
import com.urbanmove.relocation.application.port.in.PageQuery;
import com.urbanmove.relocation.application.port.in.PageResult;
import com.urbanmove.relocation.application.port.in.RelocationUseCases;
import com.urbanmove.relocation.application.port.in.Requester;
import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** La orden, la deduplicación y los eventos deben confirmarse en la misma transacción. */
class TransactionalRelocationUseCases implements RelocationUseCases, DemandHotspotHandler {

    private final RelocationService delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalRelocationUseCases(RelocationService delegate, TransactionTemplate tx, TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public RelocationOrder create(CreateOrderCommand command) {
        return tx.execute(status -> delegate.create(command));
    }

    @Override
    public Result handle(DemandHotspotDetected event) {
        return tx.execute(status -> delegate.handle(event));
    }

    @Override
    public RelocationOrder get(UUID id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public PageResult<RelocationOrder> list(Optional<RelocationStatus> status, Optional<UUID> toZoneId,
                                            PageQuery page, Requester requester) {
        return readOnlyTx.execute(transaction -> delegate.list(status, toZoneId, page, requester));
    }

    @Override
    public RelocationOrder assign(UUID id, Optional<UUID> assigneeId, Requester requester) {
        return tx.execute(status -> delegate.assign(id, assigneeId, requester));
    }

    @Override
    public RelocationOrder start(UUID id, Requester requester) {
        return tx.execute(status -> delegate.start(id, requester));
    }

    @Override
    public RelocationOrder complete(UUID id, List<UUID> resourceIds, Requester requester) {
        return tx.execute(status -> delegate.complete(id, resourceIds, requester));
    }

    @Override
    public RelocationOrder cancel(UUID id, Requester requester) {
        return tx.execute(status -> delegate.cancel(id, requester));
    }
}
