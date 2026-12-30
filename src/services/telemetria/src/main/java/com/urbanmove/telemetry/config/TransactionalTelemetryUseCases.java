package com.urbanmove.telemetry.config;

import com.urbanmove.telemetry.application.port.in.InitializeTelemetryCommand;
import com.urbanmove.telemetry.application.port.in.PageQuery;
import com.urbanmove.telemetry.application.port.in.PageResult;
import com.urbanmove.telemetry.application.port.in.RechargeVehicleCommand;
import com.urbanmove.telemetry.application.port.in.RegisterInspectionCommand;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.in.RelocateVehicleCommand;
import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;
import com.urbanmove.telemetry.application.port.in.TelemetryQueries;
import com.urbanmove.telemetry.domain.model.Telemetry;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

/** Envuelve cada caso de uso en una transacción para que la aplicación siga en Java puro. */
class TransactionalTelemetryUseCases implements TelemetryEventHandler, TelemetryQueries {

    private final TelemetryEventHandler events;
    private final TelemetryQueries queries;
    private final TransactionTemplate tx;
    private final TransactionTemplate readOnlyTx;

    TransactionalTelemetryUseCases(TelemetryEventHandler events, TelemetryQueries queries,
                                   TransactionTemplate tx, TransactionTemplate readOnlyTx) {
        this.events = events;
        this.queries = queries;
        this.tx = tx;
        this.readOnlyTx = readOnlyTx;
    }

    @Override
    public Telemetry get(UUID resourceId) {
        return readOnlyTx.execute(status -> queries.get(resourceId));
    }

    @Override
    public PageResult<Telemetry> findLowBattery(PageQuery page) {
        return readOnlyTx.execute(status -> queries.findLowBattery(page));
    }

    @Override
    public boolean initialize(InitializeTelemetryCommand command) {
        return tx.execute(status -> events.initialize(command));
    }

    @Override
    public boolean registerRide(RegisterRideCommand command) {
        return tx.execute(status -> events.registerRide(command));
    }

    @Override
    public boolean recharge(RechargeVehicleCommand command) {
        return tx.execute(status -> events.recharge(command));
    }

    @Override
    public boolean registerInspection(RegisterInspectionCommand command) {
        return tx.execute(status -> events.registerInspection(command));
    }

    @Override
    public boolean relocate(RelocateVehicleCommand command) {
        return tx.execute(status -> events.relocate(command));
    }
}
