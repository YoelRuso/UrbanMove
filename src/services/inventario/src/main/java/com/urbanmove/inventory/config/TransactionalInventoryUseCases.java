package com.urbanmove.inventory.config;

import com.urbanmove.inventory.application.InventoryService;
import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.AssetQueries;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.application.port.in.PurchaseHandler;
import com.urbanmove.inventory.application.port.in.Requester;
import com.urbanmove.inventory.application.port.in.VehiclePurchased;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro y marcar el evento
 * como tratado y dar de alta el activo se guardan juntos o no se guarda ninguno.
 */
class TransactionalInventoryUseCases implements AssetQueries, PurchaseHandler {

    private final InventoryService delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalInventoryUseCases(InventoryService delegate, TransactionTemplate tx, TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public PageResult<Asset> list(AssetFilter filter, PageQuery page, Requester requester) {
        return readOnlyTx.execute(status -> delegate.list(filter, page, requester));
    }

    @Override
    public Asset get(ResourceId id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public boolean handle(VehiclePurchased event) {
        return Boolean.TRUE.equals(tx.execute(status -> delegate.handle(event)));
    }
}
