package com.urbanmove.maintenance.adapter.in.rest;

import com.urbanmove.maintenance.application.port.in.MaintenanceUseCases;
import com.urbanmove.maintenance.application.port.in.PageQuery;
import com.urbanmove.maintenance.application.port.in.PageResult;
import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceStatus;
import com.urbanmove.maintenance.domain.MaintenanceType;
import com.urbanmove.maintenance.domain.UserId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.Optional;
import java.util.UUID;

/** Adaptador de entrada REST según src/contracts/api/mantenimiento.openapi.yaml. Los permisos, en la aplicación. */
@RestController
@RequestMapping("/api/v1/maintenance-orders")
class MaintenanceOrderController {

    private final MaintenanceUseCases useCases;
    private final RequesterResolver requesters;

    MaintenanceOrderController(MaintenanceUseCases useCases, RequesterResolver requesters) {
        this.useCases = useCases;
        this.requesters = requesters;
    }

    @PostMapping
    ResponseEntity<MaintenanceOrderResponse> open(@Valid @RequestBody OpenOrderRequest body,
                                                  @RequestHeader(IdempotencyKey.HEADER) String idempotencyKey,
                                                  HttpServletRequest http) {
        MaintenanceOrder order = useCases.open(body.resourceId(), body.type(), IdempotencyKey.validated(idempotencyKey),
                requesters.resolve(http));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(order.id()).toUri()).body(MaintenanceOrderResponse.from(order));
    }

    @GetMapping
    PageResponse<MaintenanceOrderResponse> list(@RequestParam Optional<MaintenanceStatus> status,
                                                @RequestParam Optional<UUID> resourceId,
                                                @RequestParam(defaultValue = "0") @Min(0) int page,
                                                @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE)
                                                int size,
                                                HttpServletRequest http) {
        PageResult<MaintenanceOrderResponse> result = useCases
                .list(status, resourceId, new PageQuery(page, size), requesters.resolve(http))
                .map(MaintenanceOrderResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    @GetMapping("/{id}")
    MaintenanceOrderResponse get(@PathVariable UUID id, HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.get(id, requesters.resolve(http)));
    }

    @PostMapping("/{id}/assign")
    MaintenanceOrderResponse assign(@PathVariable UUID id, @RequestBody AssignRequest body, HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.assign(id,
                Optional.ofNullable(body.assigneeId()).map(UserId::new), requesters.resolve(http)));
    }

    @PostMapping("/{id}/withdraw")
    MaintenanceOrderResponse withdraw(@PathVariable UUID id, HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.withdraw(id, requesters.resolve(http)));
    }

    @PostMapping("/{id}/tasks")
    MaintenanceOrderResponse startTask(@PathVariable UUID id, @Valid @RequestBody StartTaskRequest body,
                                       HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.startTask(id, body.type(), requesters.resolve(http)));
    }

    @PostMapping("/{id}/tasks/{taskId}/finish")
    MaintenanceOrderResponse finishTask(@PathVariable UUID id, @PathVariable UUID taskId,
                                        @Valid @RequestBody FinishTaskRequest body, HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.finishTask(id, taskId,
                Optional.ofNullable(body.notes()).filter(notes -> !notes.isBlank()), requesters.resolve(http)));
    }

    @PostMapping("/{id}/return")
    MaintenanceOrderResponse returnToService(@PathVariable UUID id, @Valid @RequestBody ReturnRequest body,
                                             HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.returnToService(id, body.zoneId(), requesters.resolve(http)));
    }

    @PostMapping("/{id}/cancel")
    MaintenanceOrderResponse cancel(@PathVariable UUID id, HttpServletRequest http) {
        return MaintenanceOrderResponse.from(useCases.cancel(id, requesters.resolve(http)));
    }

    record OpenOrderRequest(@NotNull UUID resourceId, @NotNull MaintenanceType type) {
    }

    record AssignRequest(UUID assigneeId) {
    }

    record StartTaskRequest(@NotNull MaintenanceType type) {
    }

    record FinishTaskRequest(@Size(max = 500) String notes) {
    }

    record ReturnRequest(@NotNull UUID zoneId) {
    }
}
