package com.urbanmove.maintenance.application;

import com.urbanmove.maintenance.application.port.in.MaintenanceNeed;
import com.urbanmove.maintenance.application.port.in.MaintenanceNeedHandler;
import com.urbanmove.maintenance.application.port.in.MaintenanceUseCases;
import com.urbanmove.maintenance.application.port.in.PageQuery;
import com.urbanmove.maintenance.application.port.in.PageResult;
import com.urbanmove.maintenance.application.port.in.Requester;
import com.urbanmove.maintenance.application.port.in.Role;
import com.urbanmove.maintenance.application.port.out.EventPublisher;
import com.urbanmove.maintenance.application.port.out.IdempotencyKeys;
import com.urbanmove.maintenance.application.port.out.MaintenanceOrderRepository;
import com.urbanmove.maintenance.application.port.out.ProcessedEvents;
import com.urbanmove.maintenance.domain.DomainEvent;
import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceReason;
import com.urbanmove.maintenance.domain.MaintenanceRuleException;
import com.urbanmove.maintenance.domain.MaintenanceRuleException.Rule;
import com.urbanmove.maintenance.domain.MaintenanceStatus;
import com.urbanmove.maintenance.domain.MaintenanceType;
import com.urbanmove.maintenance.domain.UserId;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Casos de uso en Java puro. La transacción que une la orden y sus eventos la pone la configuración. */
public class MaintenanceService implements MaintenanceUseCases, MaintenanceNeedHandler {

    private final MaintenanceOrderRepository orders;
    private final IdempotencyKeys idempotencyKeys;
    private final ProcessedEvents processedEvents;
    private final EventPublisher events;
    private final Clock clock;

    public MaintenanceService(MaintenanceOrderRepository orders, IdempotencyKeys idempotencyKeys,
                              ProcessedEvents processedEvents, EventPublisher events, Clock clock) {
        this.orders = orders;
        this.idempotencyKeys = idempotencyKeys;
        this.processedEvents = processedEvents;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public Result handle(MaintenanceNeed need) {
        if (!processedEvents.markProcessed(need.eventId(), need.eventType(), clock.instant())) {
            return Result.DUPLICATE;
        }
        return openIfNoneActive(MaintenanceOrder.open(need.resourceId(), workFor(need.reason()), need.reason(),
                clock.instant())) ? Result.ORDER_OPENED : Result.ALREADY_ACTIVE;
    }

    @Override
    public MaintenanceOrder open(UUID resourceId, MaintenanceType type, String idempotencyKey, Requester requester) {
        requireOperator(requester);
        Optional<UUID> previous = idempotencyKeys.find(requester.userId(), idempotencyKey);
        if (previous.isPresent()) {
            return find(previous.get()).asCreated();
        }
        MaintenanceOrder order = MaintenanceOrder.open(resourceId, type, MaintenanceReason.MANUAL, clock.instant());
        if (!idempotencyKeys.save(requester.userId(), idempotencyKey, order.id())) {
            throw new ConflictException("IDEMPOTENCY_KEY_CONFLICT",
                    "Another request with the same Idempotency-Key is in progress");
        }
        if (!openIfNoneActive(order)) {
            throw new ConflictException("ACTIVE_ORDER_EXISTS", "Resource " + resourceId + " already has an active order");
        }
        return order;
    }

    @Override
    public MaintenanceOrder get(UUID id, Requester requester) {
        requireOperator(requester);
        return find(id);
    }

    @Override
    public PageResult<MaintenanceOrder> list(Optional<MaintenanceStatus> status, Optional<UUID> resourceId,
                                             PageQuery page, Requester requester) {
        requireOperator(requester);
        return orders.find(status, resourceId, page);
    }

    @Override
    public MaintenanceOrder assign(UUID id, Optional<UserId> assignee, Requester requester) {
        // Asignar no cambia el estado del recurso, así que no se anuncia a nadie.
        return change(id, requester, (order, now) -> order.assign(assignee.orElse(requester.userId())), Optional.empty());
    }

    @Override
    public MaintenanceOrder withdraw(UUID id, Requester requester) {
        return change(id, requester, (order, now) -> order.withdraw(requester.userId(), now),
                Optional.of(MaintenanceOrder::withdrawnEvent));
    }

    @Override
    public MaintenanceOrder startTask(UUID id, MaintenanceType type, Requester requester) {
        return change(id, requester, (order, now) -> order.startTask(type, requester.userId(), now),
                Optional.of(MaintenanceOrder::lastTaskEvent));
    }

    @Override
    public MaintenanceOrder finishTask(UUID id, UUID taskId, Optional<String> notes, Requester requester) {
        return change(id, requester, (order, now) -> order.finishTask(taskId, notes, now),
                Optional.of(MaintenanceOrder::lastTaskEvent));
    }

    @Override
    public MaintenanceOrder returnToService(UUID id, UUID zoneId, Requester requester) {
        return change(id, requester, (order, now) -> order.returnToService(zoneId, now),
                Optional.of(MaintenanceOrder::returnedEvent));
    }

    @Override
    public MaintenanceOrder cancel(UUID id, Requester requester) {
        return change(id, requester, MaintenanceOrder::cancel, Optional.empty());
    }

    /** Lee la orden, le aplica el cambio, la guarda si nadie la ha tocado mientras y anuncia lo ocurrido. */
    private MaintenanceOrder change(UUID id, Requester requester,
                                    BiFunction<MaintenanceOrder, Instant, MaintenanceOrder> operation,
                                    Optional<Function<MaintenanceOrder, DomainEvent>> event) {
        requireOperator(requester);
        MaintenanceOrder changed;
        try {
            changed = operation.apply(find(id), clock.instant());
        } catch (MaintenanceRuleException e) {
            if (e.rule() == Rule.TASK_NOT_FOUND) {
                throw new NotFoundException(e.rule().name(), e.getMessage());
            }
            throw new ConflictException(e.rule().name(), e.getMessage());
        }
        if (!orders.update(changed)) {
            throw new ConflictException("INVALID_STATE", "Order " + id + " was changed by another request");
        }
        event.ifPresent(toEvent -> events.publish(toEvent.apply(changed)));
        return changed;
    }

    private boolean openIfNoneActive(MaintenanceOrder order) {
        if (!orders.insertIfNoneActive(order)) {
            return false;
        }
        events.publish(order.createdEvent());
        return true;
    }

    /** Trabajo previsto según el motivo. Quien atiende la orden puede registrar otros. */
    private static MaintenanceType workFor(MaintenanceReason reason) {
        return switch (reason) {
            case LOW_BATTERY -> MaintenanceType.RECHARGE;
            case BREAKDOWN -> MaintenanceType.REPAIR;
            case EXCESSIVE_USE, MANUAL -> MaintenanceType.INSPECTION;
        };
    }

    private MaintenanceOrder find(UUID id) {
        return orders.findById(id).orElseThrow(() ->
                new NotFoundException("MAINTENANCE_ORDER_NOT_FOUND", "Maintenance order " + id + " not found"));
    }

    private static void requireOperator(Requester requester) {
        if (!requester.has(Role.MAINTENANCE) && !requester.has(Role.ADMIN)) {
            throw new ForbiddenException("FORBIDDEN", "Role MAINTENANCE or ADMIN is required");
        }
    }
}
