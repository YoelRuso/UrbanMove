package com.urbanmove.availability.adapter.in.rest;

import com.urbanmove.availability.application.port.in.AvailabilityQueries;
import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceState;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de entrada REST según src/contracts/api/disponibilidad.openapi.yaml. Solo lectura: el estado
 * cambia por eventos. Los permisos los comprueba la aplicación.
 */
@RestController
class AvailabilityController {

    private final AvailabilityQueries queries;
    private final RequesterResolver requesters;

    AvailabilityController(AvailabilityQueries queries, RequesterResolver requesters) {
        this.queries = queries;
        this.requesters = requesters;
    }

    @GetMapping("/api/v1/availability")
    PageResponse<AvailableResource> list(@RequestParam Optional<UUID> zoneId,
                                         @RequestParam Optional<ResourceType> type,
                                         @RequestParam(defaultValue = "0") @Min(0) int page,
                                         @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                         HttpServletRequest http) {
        ReservableFilter filter = new ReservableFilter(zoneId.map(ZoneId::new), type);
        PageResult<AvailableResource> result = queries
                .listReservable(filter, new PageQuery(page, size), requesters.resolve(http))
                .map(AvailableResource::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    @GetMapping("/api/v1/availability/{resourceId}")
    ResourceAvailability get(@PathVariable UUID resourceId, HttpServletRequest http) {
        return ResourceAvailability.from(queries.get(new ResourceId(resourceId), requesters.resolve(http)));
    }

    /** {@code AvailableResource} del contrato. */
    record AvailableResource(UUID resourceId, ResourceType type, UUID zoneId) {
        static AvailableResource from(Resource r) {
            return new AvailableResource(r.id().value(), r.type(), r.zone().value());
        }
    }

    /** {@code ResourceAvailability} del contrato. */
    record ResourceAvailability(UUID resourceId, boolean reservable, ResourceState state, UUID zoneId) {
        static ResourceAvailability from(Resource r) {
            return new ResourceAvailability(r.id().value(), r.isReservable(), r.state(), r.zone().value());
        }
    }
}
