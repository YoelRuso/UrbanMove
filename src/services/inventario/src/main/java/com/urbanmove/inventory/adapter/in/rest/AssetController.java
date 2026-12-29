package com.urbanmove.inventory.adapter.in.rest;

import com.urbanmove.inventory.application.port.in.AssetFilter;
import com.urbanmove.inventory.application.port.in.AssetQueries;
import com.urbanmove.inventory.application.port.in.PageQuery;
import com.urbanmove.inventory.application.port.in.PageResult;
import com.urbanmove.inventory.domain.AdministrativeStatus;
import com.urbanmove.inventory.domain.Asset;
import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de entrada REST según src/contracts/api/inventario.openapi.yaml. Solo lectura: el alta llega
 * por el evento {@code VehiclePurchased}. Los permisos los comprueba la aplicación.
 */
@RestController
class AssetController {

    private final AssetQueries queries;
    private final RequesterResolver requesters;

    AssetController(AssetQueries queries, RequesterResolver requesters) {
        this.queries = queries;
        this.requesters = requesters;
    }

    @GetMapping("/api/v1/assets")
    PageResponse<AssetResponse> list(@RequestParam Optional<ResourceType> type,
                                     @RequestParam Optional<AdministrativeStatus> status,
                                     @RequestParam(defaultValue = "0") @Min(0) int page,
                                     @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                     HttpServletRequest http) {
        PageResult<AssetResponse> result = queries
                .list(new AssetFilter(type, status), new PageQuery(page, size), requesters.resolve(http))
                .map(AssetResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    @GetMapping("/api/v1/assets/{resourceId}")
    AssetResponse get(@PathVariable UUID resourceId, HttpServletRequest http) {
        return AssetResponse.from(queries.get(new ResourceId(resourceId), requesters.resolve(http)));
    }

    /** {@code Asset} del contrato. {@code registeredAt} es interno y no se expone. */
    record AssetResponse(UUID resourceId, ResourceType type, String model, Instant purchasedAt,
                         AdministrativeStatus administrativeStatus) {
        static AssetResponse from(Asset a) {
            return new AssetResponse(a.id().value(), a.type(), a.model(), a.purchasedAt(), a.administrativeStatus());
        }
    }
}
