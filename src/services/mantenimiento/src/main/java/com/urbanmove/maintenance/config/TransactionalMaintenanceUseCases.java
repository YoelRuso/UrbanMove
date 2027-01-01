package com.urbanmove.maintenance.config;

import com.urbanmove.maintenance.application.MaintenanceService;
import com.urbanmove.maintenance.application.port.in.MaintenanceNeed;
import com.urbanmove.maintenance.application.port.in.MaintenanceNeedHandler;
import com.urbanmove.maintenance.application.port.in.MaintenanceUseCases;
import com.urbanmove.maintenance.application.port.in.PageQuery;
import com.urbanmove.maintenance.application.port.in.PageResult;
import com.urbanmove.maintenance.application.port.in.Requester;
import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceStatus;
import com.urbanmove.maintenance.domain.MaintenanceType;
import com.urbanmove.maintenance.domain.UserId;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;
import java.util.UUID;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro, y la orden, sus tareas y el
 * evento en el outbox se guardan juntos o no se guarda nada. La consulta a Disponibilidad queda fuera.
 */
class TransactionalMaintenanceUseCases implements MaintenanceUseCases, MaintenanceNeedHandler {

    private final MaintenanceService delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalMaintenanceUseCases(MaintenanceService delegate, TransactionTemplate tx,
                                     TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public Result handle(MaintenanceNeed need) {
        return tx.execute(status -> delegate.handle(need));
    }

    @Override
    public MaintenanceOrder open(UUID resourceId, MaintenanceType type, String idempotencyKey, Requester requester) {
        return tx.execute(status -> delegate.open(resourceId, type, idempotencyKey, requester));
    }

    @Override
    public MaintenanceOrder get(UUID id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public PageResult<MaintenanceOrder> list(Optional<MaintenanceStatus> filter, Optional<UUID> resourceId,
                                             PageQuery page, Requester requester) {
        return readOnlyTx.execute(status -> delegate.list(filter, resourceId, page, requester));
    }

    @Override
    public MaintenanceOrder assign(UUID id, Optional<UserId> assignee, Requester requester) {
        return tx.execute(status -> delegate.assign(id, assignee, requester));
    }

    @Override
    public MaintenanceOrder withdraw(UUID id, Requester requester) {
        delegate.requireWithdrawable(id, requester);
        return tx.execute(status -> delegate.withdraw(id, requester));
    }

    @Override
    public MaintenanceOrder startTask(UUID id, MaintenanceType type, Requester requester) {
        return tx.execute(status -> delegate.startTask(id, type, requester));
    }

    @Override
    public MaintenanceOrder finishTask(UUID id, UUID taskId, Optional<String> notes, Requester requester) {
        return tx.execute(status -> delegate.finishTask(id, taskId, notes, requester));
    }

    @Override
    public MaintenanceOrder returnToService(UUID id, UUID zoneId, Requester requester) {
        return tx.execute(status -> delegate.returnToService(id, zoneId, requester));
    }

    @Override
    public MaintenanceOrder cancel(UUID id, Requester requester) {
        return tx.execute(status -> delegate.cancel(id, requester));
    }
}
