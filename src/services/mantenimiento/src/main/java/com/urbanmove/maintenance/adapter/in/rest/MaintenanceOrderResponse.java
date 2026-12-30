package com.urbanmove.maintenance.adapter.in.rest;

import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceReason;
import com.urbanmove.maintenance.domain.MaintenanceStatus;
import com.urbanmove.maintenance.domain.MaintenanceTask;
import com.urbanmove.maintenance.domain.MaintenanceType;
import com.urbanmove.maintenance.domain.UserId;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record MaintenanceOrderResponse(UUID id, UUID resourceId, MaintenanceType type, MaintenanceReason reason,
                                UUID incidentId, MaintenanceStatus status, UUID assigneeId, UUID returnZoneId,
                                Instant createdAt, Instant withdrawnAt, Instant closedAt, List<TaskResponse> tasks) {

    record TaskResponse(UUID id, MaintenanceType type, Instant startedAt, Instant finishedAt, UUID performedBy,
                        String notes) {

        static TaskResponse from(MaintenanceTask task) {
            return new TaskResponse(task.id(), task.type(), task.startedAt(), task.finishedAt().orElse(null),
                    task.performedBy().value(), task.notes().orElse(null));
        }
    }

    static MaintenanceOrderResponse from(MaintenanceOrder order) {
        return new MaintenanceOrderResponse(order.id(), order.resourceId(), order.type(), order.reason(),
                order.incidentId().orElse(null), order.status(), order.assignee().map(UserId::value).orElse(null),
                order.returnZoneId().orElse(null), order.createdAt(), order.withdrawnAt().orElse(null),
                order.closedAt().orElse(null),
                order.tasks().stream().map(TaskResponse::from).toList());
    }
}
