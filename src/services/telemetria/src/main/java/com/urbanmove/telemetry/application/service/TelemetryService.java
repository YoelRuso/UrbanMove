package com.urbanmove.telemetry.application.service;

import com.urbanmove.telemetry.application.exception.TelemetryNotFoundException;
import com.urbanmove.telemetry.application.port.in.InitializeTelemetryCommand;
import com.urbanmove.telemetry.application.port.in.PageQuery;
import com.urbanmove.telemetry.application.port.in.PageResult;
import com.urbanmove.telemetry.application.port.in.RechargeVehicleCommand;
import com.urbanmove.telemetry.application.port.in.RegisterInspectionCommand;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.in.RelocateVehicleCommand;
import com.urbanmove.telemetry.application.port.in.TelemetryEventHandler;
import com.urbanmove.telemetry.application.port.in.TelemetryQueries;
import com.urbanmove.telemetry.application.port.out.DistanceEstimator;
import com.urbanmove.telemetry.application.port.out.EventPublisher;
import com.urbanmove.telemetry.application.port.out.ProcessedEvents;
import com.urbanmove.telemetry.application.port.out.TelemetryRepository;
import com.urbanmove.telemetry.domain.model.Telemetry;
import com.urbanmove.telemetry.domain.policy.BatteryConsumptionPolicy;
import com.urbanmove.telemetry.domain.policy.TelemetryEventPolicy;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Servicio de aplicación. Java puro: la transacción la pone {@code config.TransactionalTelemetryUseCases},
 * de modo que marcar el evento y cambiar la telemetría se guardan juntos o no se guarda ninguno.
 */
public class TelemetryService implements TelemetryEventHandler, TelemetryQueries {

    private final TelemetryRepository repository;
    private final ProcessedEvents processedEvents;
    private final EventPublisher publisher;
    private final DistanceEstimator distances;
    private final TelemetryEventPolicy eventPolicy;
    private final BatteryConsumptionPolicy consumptionPolicy;
    private final Clock clock;

    public TelemetryService(TelemetryRepository repository, ProcessedEvents processedEvents,
                            EventPublisher publisher, DistanceEstimator distances,
                            TelemetryEventPolicy eventPolicy, BatteryConsumptionPolicy consumptionPolicy,
                            Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.processedEvents = Objects.requireNonNull(processedEvents, "processedEvents");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
        this.distances = Objects.requireNonNull(distances, "distances");
        this.eventPolicy = Objects.requireNonNull(eventPolicy, "eventPolicy");
        this.consumptionPolicy = Objects.requireNonNull(consumptionPolicy, "consumptionPolicy");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Telemetry get(UUID resourceId) {
        return repository.findByResourceId(resourceId)
                .orElseThrow(() -> new TelemetryNotFoundException(resourceId.toString()));
    }

    @Override
    public PageResult<Telemetry> findLowBattery(PageQuery page) {
        return repository.findWithBatteryAtMost(TelemetryEventPolicy.LOW_BATTERY_THRESHOLD, page);
    }

    @Override
    public boolean initialize(InitializeTelemetryCommand command) {
        if (!markProcessed(command.eventId(), "VehiclePurchased")) {
            return false;
        }
        // Puede existir ya si un viaje llegó antes que la compra: se respeta lo guardado.
        if (repository.findByResourceId(command.resourceId()).isEmpty()) {
            repository.save(Telemetry.initialize(command.resourceId(), command.zoneId(), command.occurredAt()));
        }
        return true;
    }

    @Override
    public boolean registerRide(RegisterRideCommand command) {
        if (!markProcessed(command.eventId(), "RideFinished")) {
            return false;
        }
        // Recurso desconocido (comprado antes de escuchar las compras): se crea con la batería completa.
        Telemetry current = repository.findByResourceId(command.resourceId())
                .orElseGet(() -> Telemetry.initialize(command.resourceId(), command.destinationZoneId(),
                        command.occurredAt()));
        long distance = distances.estimateMeters(command.originZoneId(), command.destinationZoneId(),
                command.durationSeconds());
        Telemetry updated = current.registerRide(command.destinationZoneId(), distance,
                consumptionPolicy.calculateConsumption(command.durationSeconds()), command.occurredAt());
        repository.save(updated);
        eventPolicy.detectEvents(current, updated).forEach(publisher::publish);
        return true;
    }

    @Override
    public boolean recharge(RechargeVehicleCommand command) {
        return change(command.eventId(), "MaintenanceTaskFinished", command.resourceId(),
                current -> current.recharge(command.newBatteryPercent(), command.occurredAt()));
    }

    @Override
    public boolean registerInspection(RegisterInspectionCommand command) {
        return change(command.eventId(), "MaintenanceTaskFinished", command.resourceId(),
                current -> current.registerInspection(command.occurredAt()));
    }

    @Override
    public boolean relocate(RelocateVehicleCommand command) {
        return change(command.eventId(), "VehicleRelocated", command.resourceId(),
                current -> current.relocate(command.newZoneId(), command.occurredAt()));
    }

    private boolean change(UUID eventId, String eventType, UUID resourceId, UnaryOperator<Telemetry> operation) {
        if (!markProcessed(eventId, eventType)) {
            return false;
        }
        repository.save(operation.apply(get(resourceId)));
        return true;
    }

    private boolean markProcessed(UUID eventId, String eventType) {
        return processedEvents.markProcessed(eventId, eventType, clock.instant());
    }
}
