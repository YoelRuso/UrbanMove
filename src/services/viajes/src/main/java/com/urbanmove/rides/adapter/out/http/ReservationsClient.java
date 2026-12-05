package com.urbanmove.rides.adapter.out.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.application.RideAccessDeniedException;
import com.urbanmove.rides.application.port.out.ReservationGateway;
import com.urbanmove.rides.application.port.out.ReservationSnapshot;
import com.urbanmove.rides.application.port.out.ReservationState;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de salida HTTP hacia Reservas: {@code GET /api/v1/reservations/{id}}, para validar dueño, recurso y
 * estado al iniciar un viaje con reserva. Reservas responde 403 si la reserva es de otro usuario.
 */
@Component
class ReservationsClient implements ReservationGateway {

    private final DownstreamGet get;

    ReservationsClient(@Value("${urbanmove.reservations.base-url}") String baseUrl, HttpSettings settings) {
        this.get = new DownstreamGet(Dependency.RESERVATIONS, baseUrl, settings);
    }

    @Override
    public Optional<ReservationSnapshot> find(ReservationId id) {
        return get.get("/api/v1/reservations/{id}", id.value(), ReservationResponse.class,
                        () -> new RideAccessDeniedException("Reservation belongs to another user"))
                .map(ReservationsClient::toSnapshot);
    }

    private static ReservationSnapshot toSnapshot(ReservationResponse body) {
        try {
            return new ReservationSnapshot(new UserId(body.userId()), new ResourceId(body.resourceId()),
                    new ZoneId(body.zoneId()), ReservationState.valueOf(body.status()), body.expiresAt());
        } catch (NullPointerException | IllegalArgumentException e) {
            throw new DependencyUnreachableException(Dependency.RESERVATIONS,
                    "Reservations answered a reservation that does not follow its contract", e);
        }
    }

    /** Reserva según src/contracts/api/reservas.openapi.yaml. Se ignoran los campos que no se usan. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReservationResponse(UUID userId, UUID resourceId, UUID zoneId, String status, Instant expiresAt) {
    }
}
