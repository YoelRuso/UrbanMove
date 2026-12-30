package com.urbanmove.telemetry.adapter.in.events;

import com.urbanmove.telemetry.application.port.in.InitializeTelemetryCommand;
import com.urbanmove.telemetry.application.port.in.RechargeVehicleCommand;
import com.urbanmove.telemetry.application.port.in.RegisterInspectionCommand;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.in.RelocateVehicleCommand;
import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;

import java.util.ArrayList;
import java.util.List;

/** Apunta los comandos que recibe; responde lo que se le diga. */
class RecordingHandler implements TelemetryEventHandler {

    final List<Object> commands = new ArrayList<>();
    private final boolean applied;

    RecordingHandler() {
        this(true);
    }

    RecordingHandler(boolean applied) {
        this.applied = applied;
    }

    @Override
    public boolean initialize(InitializeTelemetryCommand command) {
        return record(command);
    }

    @Override
    public boolean registerRide(RegisterRideCommand command) {
        return record(command);
    }

    @Override
    public boolean recharge(RechargeVehicleCommand command) {
        return record(command);
    }

    @Override
    public boolean registerInspection(RegisterInspectionCommand command) {
        return record(command);
    }

    @Override
    public boolean relocate(RelocateVehicleCommand command) {
        return record(command);
    }

    private boolean record(Object command) {
        commands.add(command);
        return applied;
    }
}
