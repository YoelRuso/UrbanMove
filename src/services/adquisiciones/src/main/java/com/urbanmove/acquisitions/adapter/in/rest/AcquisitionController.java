package com.urbanmove.acquisitions.adapter.in.rest;

import com.urbanmove.acquisitions.application.port.in.AcquisitionUseCases;
import com.urbanmove.acquisitions.application.port.in.PageQuery;
import com.urbanmove.acquisitions.application.port.in.PageResult;
import com.urbanmove.acquisitions.application.port.in.RegisterAcquisitionCommand;
import com.urbanmove.acquisitions.domain.Acquisition;
import com.urbanmove.acquisitions.domain.ResourceType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Adaptador de entrada REST según src/contracts/api/adquisiciones.openapi.yaml. Los permisos, en la aplicación. */
@RestController
@RequestMapping("/api/v1/acquisitions")
class AcquisitionController {

    private final AcquisitionUseCases useCases;
    private final RequesterResolver requesters;

    AcquisitionController(AcquisitionUseCases useCases, RequesterResolver requesters) {
        this.useCases = useCases;
        this.requesters = requesters;
    }

    @PostMapping
    ResponseEntity<AcquisitionResponse> register(@Valid @RequestBody AcquisitionRequest body,
                                                 @RequestHeader(IdempotencyKey.HEADER) String idempotencyKey,
                                                 HttpServletRequest http) {
        Acquisition acquisition = useCases.register(new RegisterAcquisitionCommand(requesters.resolve(http),
                body.resourceType(), body.model(), body.quantity(), body.initialZoneId(),
                Optional.ofNullable(body.purchasedAt()), IdempotencyKey.validated(idempotencyKey)));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(acquisition.id()).toUri()).body(AcquisitionResponse.from(acquisition));
    }

    @GetMapping("/{id}")
    AcquisitionResponse get(@PathVariable UUID id, HttpServletRequest http) {
        return AcquisitionResponse.from(useCases.get(id, requesters.resolve(http)));
    }

    @GetMapping
    PageResponse<AcquisitionResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                           HttpServletRequest http) {
        PageResult<AcquisitionResponse> result = useCases
                .list(new PageQuery(page, size), requesters.resolve(http)).map(AcquisitionResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    record AcquisitionRequest(@NotNull ResourceType resourceType,
                              @NotBlank @Size(max = Acquisition.MAX_MODEL_LENGTH) String model,
                              @NotNull @Min(1) @Max(Acquisition.MAX_QUANTITY) Integer quantity,
                              @NotNull UUID initialZoneId, Instant purchasedAt) {
    }
}
