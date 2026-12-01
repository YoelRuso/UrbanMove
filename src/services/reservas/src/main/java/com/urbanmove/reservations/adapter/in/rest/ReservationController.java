package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.PageQuery;
import com.urbanmove.reservations.application.port.in.PageResult;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de entrada REST según la propuesta de API de Reservas
 * (docs/02-servicios/apis-de-servicios-propuestas.md). Solo depende del puerto {@link ReservationUseCases};
 * los permisos los comprueba la aplicación.
 *
 * <p>PENDIENTE (decisión 8 de la propuesta de contratos): la cabecera {@code Idempotency-Key} al crear.
 * Mientras tanto, repetir la petición no crea otra reserva: el recurso ya está reservado y responde 409.
 */
@RestController
class ReservationController {

    private final ReservationUseCases useCases;
    private final RequesterResolver requesters;

    ReservationController(ReservationUseCases useCases, RequesterResolver requesters) {
        this.useCases = useCases;
        this.requesters = requesters;
    }

    @PostMapping("/api/v1/reservations")
    ResponseEntity<ReservationResponse> create(@Valid @RequestBody CreateReservationRequest body,
                                               HttpServletRequest http) {
        Reservation reservation = useCases.create(
                new CreateReservationCommand(requesters.resolve(http), new ResourceId(body.resourceId())));
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(reservation.id().value()).toUri();
        return ResponseEntity.created(location).body(ReservationResponse.from(reservation));
    }

    @GetMapping("/api/v1/reservations/{id}")
    ReservationResponse get(@PathVariable UUID id, HttpServletRequest http) {
        return ReservationResponse.from(useCases.get(new ReservationId(id), requesters.resolve(http)));
    }

    @GetMapping("/api/v1/reservations")
    PageResponse<ReservationResponse> list(@RequestParam Optional<ReservationStatus> status,
                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(PageQuery.MAX_SIZE) int size,
                                           HttpServletRequest http) {
        PageResult<ReservationResponse> result = useCases
                .list(status, new PageQuery(page, size), requesters.resolve(http))
                .map(ReservationResponse::from);
        return new PageResponse<>(result.items(), result.page(), result.size(), result.totalElements());
    }

    @PostMapping("/api/v1/reservations/{id}/confirm")
    ReservationResponse confirm(@PathVariable UUID id, HttpServletRequest http) {
        return ReservationResponse.from(useCases.confirm(new ReservationId(id), requesters.resolve(http)));
    }

    @PostMapping("/api/v1/reservations/{id}/cancel")
    ReservationResponse cancel(@PathVariable UUID id, HttpServletRequest http) {
        return ReservationResponse.from(useCases.cancel(new ReservationId(id), requesters.resolve(http)));
    }

    /** Lo llama la Lambda de expiración cada minuto. Solo rol {@code SYSTEM}. */
    @PostMapping("/internal/v1/reservations/expire")
    ExpireResponse expire(HttpServletRequest http) {
        return new ExpireResponse(useCases.expireDue(requesters.resolve(http)));
    }

    record CreateReservationRequest(@NotNull UUID resourceId) {
    }

    record ExpireResponse(int expired) {
    }
}
