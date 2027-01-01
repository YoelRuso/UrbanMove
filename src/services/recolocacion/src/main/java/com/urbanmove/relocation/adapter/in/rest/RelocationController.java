package com.urbanmove.relocation.adapter.in.rest;

import com.urbanmove.relocation.application.port.in.CreateOrderCommand;
import com.urbanmove.relocation.application.port.in.PageQuery;
import com.urbanmove.relocation.application.port.in.PageResult;
import com.urbanmove.relocation.application.port.in.RelocationUseCases;
import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationStatus;
import com.urbanmove.relocation.domain.ResourceType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/relocation-orders")
class RelocationController {

    private final RelocationUseCases useCases;
    private final RequesterResolver requesters;

    RelocationController(RelocationUseCases useCases, RequesterResolver requesters) {
        this.useCases = useCases;
        this.requesters = requesters;
    }

    @PostMapping
    ResponseEntity<RelocationOrderResponse> create(@Valid @RequestBody CreateOrderRequest body,
                                                    @RequestHeader(IdempotencyKey.HEADER) String idempotencyKey,
                                                    HttpServletRequest http) {
        RelocationOrder order = useCases.create(new CreateOrderCommand(requesters.resolve(http), body.fromZoneId(),
                body.toZoneId(), body.resourceType(), body.quantity(), IdempotencyKey.validated(idempotencyKey)));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(order.id()).toUri()).body(RelocationOrderResponse.from(order));
    }

    @GetMapping("/{id}")
    RelocationOrderResponse get(@PathVariable UUID id, HttpServletRequest http) {
        return RelocationOrderResponse.from(useCases.get(id, requesters.resolve(http)));
    }

    @GetMapping
    PageResponse<RelocationOrderResponse> list(@RequestParam Optional<RelocationStatus> status,
                                               @RequestParam Optional<UUID> toZoneId,
                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                               HttpServletRequest http) {
        PageResult<RelocationOrderResponse> result = useCases
                .list(status, toZoneId, new PageQuery(page, size), requesters.resolve(http))
                .map(RelocationOrderResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    @PostMapping("/{id}/assign")
    RelocationOrderResponse assign(@PathVariable UUID id, @RequestBody AssignRequest body, HttpServletRequest http) {
        return RelocationOrderResponse.from(useCases.assign(id, Optional.ofNullable(body.assigneeId()),
                requesters.resolve(http)));
    }

    @PostMapping("/{id}/start")
    RelocationOrderResponse start(@PathVariable UUID id, HttpServletRequest http) {
        return RelocationOrderResponse.from(useCases.start(id, requesters.resolve(http)));
    }

    @PostMapping("/{id}/complete")
    RelocationOrderResponse complete(@PathVariable UUID id, @RequestBody CompleteRequest body,
                                     HttpServletRequest http) {
        return RelocationOrderResponse.from(useCases.complete(id, body.resourceIds(), requesters.resolve(http)));
    }

    @PostMapping("/{id}/cancel")
    RelocationOrderResponse cancel(@PathVariable UUID id, HttpServletRequest http) {
        return RelocationOrderResponse.from(useCases.cancel(id, requesters.resolve(http)));
    }

    record CreateOrderRequest(@NotNull UUID fromZoneId, @NotNull UUID toZoneId, @NotNull ResourceType resourceType,
                              @NotNull @Min(1) @Max(RelocationOrder.MAX_QUANTITY) Integer quantity) {
    }

    record AssignRequest(UUID assigneeId) {
    }

    record CompleteRequest(List<UUID> resourceIds) {
    }
}
