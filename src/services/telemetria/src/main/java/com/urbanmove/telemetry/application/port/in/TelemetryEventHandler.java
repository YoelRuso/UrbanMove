package com.urbanmove.telemetry.application.port.in;

/**
 * Puerto de entrada de los hechos que cambian la telemetría. Cada operación devuelve {@code false} si el
 * {@code eventId} ya se había tratado.
 */
public interface TelemetryEventHandler {

    boolean initialize(InitializeTelemetryCommand command);

    boolean registerRide(RegisterRideCommand command);

    boolean recharge(RechargeVehicleCommand command);

    boolean registerInspection(RegisterInspectionCommand command);

    boolean relocate(RelocateVehicleCommand command);
}
