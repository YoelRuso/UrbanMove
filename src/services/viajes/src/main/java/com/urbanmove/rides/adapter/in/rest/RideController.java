package com.urbanmove.rides.adapter.in.rest;

import com.urbanmove.rides.application.port.in.PageQuery;
import com.urbanmove.rides.application.port.in.PageResult;
import com.urbanmove.rides.application.port.in.RideUseCases;
import com.urbanmove.rides.application.port.in.StartRideCommand;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideId;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.ZoneId;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de entrada REST según el contrato src/contracts/api/viajes.openapi.yaml. Solo depende del puerto
 * {@link RideUseCases}; los permisos los comprueba la aplicación. El usuario sale siempre de quien hace la
 * petición, nunca del cuerpo.
 */
@RestController
class RideController {

    static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    static final int MAX_IDEMPOTENCY_KEY_LENGTH = 200;

    private final RideUseCases useCases;
    private final RequesterResolver requesters;

    RideController(RideUseCases useCases, RequesterResolver requesters) {
        this.useCases = useCases;
        this.requesters = requesters;
    }

    @PostMapping("/api/v1/rides")
    ResponseEntity<RideResponse> start(@Valid @RequestBody StartRideRequest body,
                                       @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
                                       HttpServletRequest http) {
        if (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new InvalidIdempotencyKeyException(
                    IDEMPOTENCY_KEY + " must have between 1 and " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        Ride ride = useCases.start(new StartRideCommand(requesters.resolve(http), new ResourceId(body.resourceId()),
                Optional.ofNullable(body.reservationId()).map(ReservationId::new), idempotencyKey));
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(ride.id().value()).toUri();
        return ResponseEntity.created(location).body(RideResponse.from(ride));
    }

    @PostMapping("/api/v1/rides/{id}/finish")
    RideResponse finish(@PathVariable UUID id, @Valid @RequestBody FinishRideRequest body, HttpServletRequest http) {
        return RideResponse.from(useCases.finish(new RideId(id), new ZoneId(body.destinationZoneId()),
                requesters.resolve(http)));
    }

    @GetMapping("/api/v1/rides/{id}")
    RideResponse get(@PathVariable UUID id, HttpServletRequest http) {
        return RideResponse.from(useCases.get(new RideId(id), requesters.resolve(http)));
    }

    @GetMapping("/api/v1/rides")
    PageResponse<RideResponse> list(@RequestParam Optional<RideStatus> status,
                                    @RequestParam(defaultValue = "0") @Min(0) int page,
                                    @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                    HttpServletRequest http) {
        PageResult<RideResponse> result = useCases
                .list(status, new PageQuery(page, size), requesters.resolve(http))
                .map(RideResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.total());
    }

    record StartRideRequest(@NotNull UUID resourceId, UUID reservationId) {
    }

    record FinishRideRequest(@NotNull UUID destinationZoneId) {
    }
}
