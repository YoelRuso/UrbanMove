package com.urbanmove.maintenance.domain;

import com.urbanmove.maintenance.domain.MaintenanceRuleException.Rule;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Orden de mantenimiento de un recurso: desde que se detecta la necesidad hasta que vuelve a la calle.
 *
 * <pre>
 * OPEN --retirar--&gt; IN_PROGRESS --devolver--&gt; COMPLETED
 *   `--cancelar--&gt; CANCELLED
 * </pre>
 *
 * <p>Inmutable: cada operación comprueba sus reglas y devuelve una copia. {@code version} es la que se leyó de
 * la base, para que dos cambios simultáneos no se pisen.
 */
public record MaintenanceOrder(UUID id, UUID resourceId, MaintenanceType type, MaintenanceReason reason,
                               Optional<UUID> incidentId, MaintenanceStatus status, Optional<UserId> assignee,
                               Optional<UUID> returnZoneId, Instant createdAt, Optional<Instant> withdrawnAt,
                               Optional<Instant> closedAt, List<MaintenanceTask> tasks, int version) {

    public static final String ORDER_CREATED = "MaintenanceOrderCreated";
    public static final String ORDER_CANCELLED = "MaintenanceOrderCancelled";
    public static final String VEHICLE_WITHDRAWN = "VehicleWithdrawnForMaintenance";
    public static final String TASK_STARTED = "MaintenanceTaskStarted";
    public static final String TASK_FINISHED = "MaintenanceTaskFinished";
    public static final String VEHICLE_RETURNED = "VehicleReturnedToService";

    public MaintenanceOrder {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(incidentId, "incidentId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(assignee, "assignee");
        Objects.requireNonNull(returnZoneId, "returnZoneId");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(withdrawnAt, "withdrawnAt");
        Objects.requireNonNull(closedAt, "closedAt");
        tasks = List.copyOf(tasks);
    }

    public static MaintenanceOrder open(UUID resourceId, MaintenanceType type, MaintenanceReason reason,
                                        Optional<UUID> incidentId, Instant now) {
        return new MaintenanceOrder(UUID.randomUUID(), resourceId, type, reason, incidentId, MaintenanceStatus.OPEN,
                Optional.empty(), Optional.empty(), now, Optional.empty(), Optional.empty(), List.of(), 0);
    }

    /** Como estaba al crearla: repetir la petición de alta devuelve esto aunque la orden haya avanzado. */
    public MaintenanceOrder asCreated() {
        return new MaintenanceOrder(id, resourceId, type, reason, incidentId, MaintenanceStatus.OPEN,
                Optional.empty(), Optional.empty(), createdAt, Optional.empty(), Optional.empty(), List.of(), 0);
    }

    /** Asigna o reasigna la orden mientras esté activa. */
    public MaintenanceOrder assign(UserId worker) {
        if (status != MaintenanceStatus.OPEN && status != MaintenanceStatus.IN_PROGRESS) {
            throw invalidState("assign");
        }
        return new MaintenanceOrder(id, resourceId, type, reason, incidentId, status, Optional.of(worker), returnZoneId,
                createdAt, withdrawnAt, closedAt, tasks, version);
    }

    /** El recurso sale de la calle. Si nadie tenía la orden, pasa a ser de quien lo retira. */
    public MaintenanceOrder withdraw(UserId worker, Instant now) {
        require(MaintenanceStatus.OPEN, "withdraw");
        return new MaintenanceOrder(id, resourceId, type, reason, incidentId, MaintenanceStatus.IN_PROGRESS,
                Optional.of(assignee.orElse(worker)), returnZoneId, createdAt, Optional.of(now), closedAt, tasks, version);
    }

    public MaintenanceOrder startTask(MaintenanceType taskType, UserId worker, Instant now) {
        require(MaintenanceStatus.IN_PROGRESS, "start a task on");
        requireNoRunningTask();
        List<MaintenanceTask> updated = new ArrayList<>(tasks);
        updated.add(MaintenanceTask.start(taskType, worker, now));
        return withTasks(updated);
    }

    public MaintenanceOrder finishTask(UUID taskId, Optional<String> notes, Instant now) {
        MaintenanceTask task = tasks.stream().filter(t -> t.id().equals(taskId)).findFirst()
                .orElseThrow(() -> new MaintenanceRuleException(Rule.TASK_NOT_FOUND,
                        "Task " + taskId + " is not part of order " + id));
        if (!task.isRunning()) {
            throw new MaintenanceRuleException(Rule.INVALID_STATE, "Task " + taskId + " is already finished");
        }
        return withTasks(tasks.stream().map(t -> t.equals(task) ? t.finish(notes, now) : t).toList());
    }

    /** El recurso vuelve a la calle en {@code zoneId}, con al menos un trabajo hecho y ninguno a medias. */
    public MaintenanceOrder returnToService(UUID zoneId, Instant now) {
        require(MaintenanceStatus.IN_PROGRESS, "return the vehicle of");
        requireNoRunningTask();
        if (tasks.isEmpty()) {
            throw new MaintenanceRuleException(Rule.NO_FINISHED_TASK, "Order " + id + " has no finished task");
        }
        return new MaintenanceOrder(id, resourceId, type, reason, incidentId, MaintenanceStatus.COMPLETED, assignee,
                Optional.of(zoneId), createdAt, withdrawnAt, Optional.of(now), tasks, version);
    }

    public MaintenanceOrder cancel(Instant now) {
        require(MaintenanceStatus.OPEN, "cancel");
        return new MaintenanceOrder(id, resourceId, type, reason, incidentId, MaintenanceStatus.CANCELLED, assignee,
                returnZoneId, createdAt, withdrawnAt, Optional.of(now), tasks, version);
    }

    public DomainEvent createdEvent() {
        Map<String, Object> payload = basePayload();
        payload.put("type", type);
        payload.put("reason", reason);
        incidentId.ifPresent(incident -> payload.put("incidentId", incident));
        return new DomainEvent(ORDER_CREATED, id, createdAt, payload);
    }

    /** Disponibilidad y la Lambda de detección lo necesitan para olvidar el aviso que abrió la orden. */
    public DomainEvent cancelledEvent() {
        return new DomainEvent(ORDER_CANCELLED, id, closedAt.orElseThrow(), basePayload());
    }

    public DomainEvent withdrawnEvent() {
        Map<String, Object> payload = basePayload();
        payload.put("reason", reason);
        return new DomainEvent(VEHICLE_WITHDRAWN, id, withdrawnAt.orElseThrow(), payload);
    }

    /** Evento de la última tarea: empezada si está en curso y terminada si no. */
    public DomainEvent lastTaskEvent() {
        MaintenanceTask task = tasks.getLast();
        Map<String, Object> payload = basePayload();
        payload.put("taskType", task.type());
        return new DomainEvent(task.isRunning() ? TASK_STARTED : TASK_FINISHED, id,
                task.finishedAt().orElse(task.startedAt()), payload);
    }

    public DomainEvent returnedEvent() {
        Map<String, Object> payload = basePayload();
        payload.put("zoneId", returnZoneId.orElseThrow());
        return new DomainEvent(VEHICLE_RETURNED, id, closedAt.orElseThrow(), payload);
    }

    private Map<String, Object> basePayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resourceId", resourceId);
        payload.put("maintenanceOrderId", id);
        return payload;
    }

    private MaintenanceOrder withTasks(List<MaintenanceTask> updated) {
        return new MaintenanceOrder(id, resourceId, type, reason, incidentId, status, assignee, returnZoneId, createdAt,
                withdrawnAt, closedAt, updated, version);
    }

    private void requireNoRunningTask() {
        if (tasks.stream().anyMatch(MaintenanceTask::isRunning)) {
            throw new MaintenanceRuleException(Rule.TASK_IN_PROGRESS, "Order " + id + " has a task in progress");
        }
    }

    private void require(MaintenanceStatus expected, String action) {
        if (status != expected) {
            throw invalidState(action);
        }
    }

    private MaintenanceRuleException invalidState(String action) {
        return new MaintenanceRuleException(Rule.INVALID_STATE, "Cannot " + action + " order " + id + " in " + status);
    }
}
