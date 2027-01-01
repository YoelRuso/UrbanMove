package com.urbanmove.availability.application;

import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.Requester;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.application.port.in.ResourceEvent;
import com.urbanmove.availability.application.port.in.ResourceEventHandler;
import com.urbanmove.availability.application.port.in.Role;
import com.urbanmove.availability.application.port.out.ProcessedEvents;
import com.urbanmove.availability.application.port.out.ResourceRepository;
import com.urbanmove.availability.domain.InvalidTransitionException;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Casos de uso de Disponibilidad. Java puro: las transacciones las pone {@code config} alrededor, de modo
 * que marcar el evento como tratado y cambiar el estado se guardan juntos o no se guarda ninguno.
 */
public class AvailabilityService implements AvailabilityQueries, ResourceEventHandler {

    private final ResourceRepository resources;
    private final ProcessedEvents processedEvents;
    private final Clock clock;

    public AvailabilityService(ResourceRepository resources, ProcessedEvents processedEvents, Clock clock) {
        this.resources = Objects.requireNonNull(resources, "resources");
        this.processedEvents = Objects.requireNonNull(processedEvents, "processedEvents");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public PageResult<Resource> listReservable(ReservableFilter filter, PageQuery page, Requester requester) {
        if (!requester.hasAny(Role.USER)) {
            throw new AccessDeniedException("Listing available resources requires role USER");
        }
        return resources.findReservable(filter, page);
    }

    @Override
    public Resource get(ResourceId id, Requester requester) {
        if (!requester.hasAny(Role.USER, Role.MAINTENANCE, Role.ADMIN, Role.SYSTEM)) {
            throw new AccessDeniedException("Reading a resource requires a role");
        }
        return resources.findById(id).orElseThrow(() -> new ResourceNotFoundException(id));
    }

    @Override
    public boolean handle(ResourceEvent event) {
        Instant now = clock.instant();
        if (!processedEvents.markProcessed(event.eventId(), event.eventType(), now)) {
            return false;
        }
        if (event instanceof ResourceEvent.VehiclePurchased purchased) {
            register(purchased, now);
            return true;
        }
        Resource resource = resources.findById(event.resourceId())
                .orElseThrow(() -> new ResourceNotFoundException(event.resourceId()));
        switch (event) {
            case ResourceEvent.VehicleReserved e -> resource.reserve(now);
            case ResourceEvent.ReservationCancelled e -> resource.releaseReservation(e.eventType(), now);
            case ResourceEvent.ReservationExpired e -> resource.releaseReservation(e.eventType(), now);
            case ResourceEvent.RideStarted e -> resource.startRide(now);
            case ResourceEvent.RideFinished e -> resource.finishRide(e.destination(), now);
            case ResourceEvent.VehiclePurchased e -> throw new IllegalStateException("handled above");
        }
        if (!resources.updateIfUnchanged(resource)) {
            throw new ConcurrentResourceUpdateException(resource.id());
        }
        return true;
    }

    private void register(ResourceEvent.VehiclePurchased event, Instant now) {
        Resource resource = Resource.purchased(event.resourceId(), event.type(), event.initialZone(), now);
        if (!resources.insert(resource)) {
            // Un segundo VehiclePurchased con otro eventId para el mismo recurso no es un repetido: es un error.
            Resource existing = resources.findById(event.resourceId()).orElseThrow();
            throw new InvalidTransitionException(event.resourceId(), existing.state(), event.eventType());
        }
    }
}
