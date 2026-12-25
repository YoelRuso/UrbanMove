package com.urbanmove.rides.config;

import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.application.port.in.Requester;
import com.urbanmove.rides.application.port.in.RideUseCases;
import com.urbanmove.rides.application.port.in.StartRideCommand;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.ZoneId;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Envuelve cada caso de uso en una transacción. Así la aplicación sigue en Java puro y el viaje y su evento
 * en el outbox se guardan juntos o no se guarda ninguno.
 *
 * <p>Las llamadas a Reservas, Disponibilidad y Zonas quedan dentro de la transacción: tienen timeouts cortos
 * (docs/06-estandares/estandares-transversales.md), así que la conexión a la base no se retiene mucho.
 */
class TransactionalRideUseCases implements RideUseCases {

    private final RideUseCases delegate;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalRideUseCases(RideUseCases delegate, TransactionTemplate tx, TransactionTemplate readOnlyTx) {
        this.delegate = delegate;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public Ride start(StartRideCommand command) {
        return tx.execute(status -> delegate.start(command));
    }

    @Override
    public Ride finish(RideId id, ZoneId destination, Requester requester) {
        return tx.execute(status -> delegate.finish(id, destination, requester));
    }

    @Override
    public Ride get(RideId id, Requester requester) {
        return readOnlyTx.execute(status -> delegate.get(id, requester));
    }

    @Override
    public PageResult<Ride> list(Optional<RideStatus> filter, PageQuery page, Requester requester) {
        return readOnlyTx.execute(status -> delegate.list(filter, page, requester));
    }
}
