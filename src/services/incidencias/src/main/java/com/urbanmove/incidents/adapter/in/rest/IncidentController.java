package com.urbanmove.incidents.adapter.in.rest;

import com.urbanmove.incidents.application.port.in.IncidentUseCases;
import com.urbanmove.incidents.application.port.in.PageQuery;
import com.urbanmove.incidents.application.port.in.PageResult;
import com.urbanmove.incidents.application.port.in.ReportIncidentCommand;
import com.urbanmove.incidents.domain.Incident;
import com.urbanmove.incidents.domain.IncidentStatus;
import com.urbanmove.incidents.domain.IncidentType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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

@RestController
@RequestMapping("/api/v1/incidents")
class IncidentController {

    private final IncidentUseCases useCases;
    private final RequesterResolver requesters;

    IncidentController(IncidentUseCases useCases, RequesterResolver requesters) {
        this.useCases = useCases;
        this.requesters = requesters;
    }

    @PostMapping
    ResponseEntity<IncidentResponse> report(@Valid @RequestBody ReportRequest body,
                                            @RequestHeader(IdempotencyKey.HEADER) String idempotencyKey,
                                            HttpServletRequest http) {
        Incident incident = useCases.report(new ReportIncidentCommand(requesters.resolve(http), body.resourceId(),
                body.type(), body.description(), IdempotencyKey.validated(idempotencyKey)));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(incident.id()).toUri()).body(IncidentResponse.from(incident));
    }

    @GetMapping("/{id}")
    IncidentResponse get(@PathVariable UUID id, HttpServletRequest http) {
        return IncidentResponse.from(useCases.get(id, requesters.resolve(http)));
    }

    @GetMapping
    PageResponse<IncidentResponse> list(@RequestParam Optional<IncidentStatus> status,
                                        @RequestParam Optional<UUID> resourceId,
                                        @RequestParam(defaultValue = "0") @Min(0) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                        HttpServletRequest http) {
        PageResult<IncidentResponse> result = useCases
                .list(status, resourceId, new PageQuery(page, size), requesters.resolve(http)).map(IncidentResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    @PostMapping("/{id}/resolve")
    IncidentResponse resolve(@PathVariable UUID id, @Valid @RequestBody ResolveRequest body, HttpServletRequest http) {
        return IncidentResponse.from(useCases.resolve(id, body.resolution(), requesters.resolve(http)));
    }

    record ReportRequest(@NotNull UUID resourceId, @NotNull IncidentType type,
                         @NotBlank @Size(max = Incident.MAX_TEXT_LENGTH) String description) {
    }

    record ResolveRequest(@NotEmpty @Size(max = Incident.MAX_TEXT_LENGTH) String resolution) {
    }
}
