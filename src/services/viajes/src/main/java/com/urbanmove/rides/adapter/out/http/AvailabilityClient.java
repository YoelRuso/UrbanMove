package com.urbanmove.rides.adapter.out.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.application.port.out.AvailabilityGateway;
import com.urbanmove.rides.application.port.out.ResourceAvailability;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de salida HTTP hacia Disponibilidad: {@code GET /api/v1/availability/{resourceId}}, para iniciar un
 * viaje sin reserva.
 */
@Component
class AvailabilityClient implements AvailabilityGateway {

    private final DownstreamGet get;

    AvailabilityClient(@Value("${urbanmove.availability.base-url}") String baseUrl, HttpSettings settings) {
        this.get = new DownstreamGet(Dependency.AVAILABILITY, baseUrl, settings);
    }

    @Override
    public Optional<ResourceAvailability> availabilityOf(ResourceId resource) {
        return get.get("/api/v1/availability/{resourceId}", resource.value(), AvailabilityResponse.class,
                        () -> new DependencyUnreachableException(Dependency.AVAILABILITY,
                                "Availability refused the request"))
                .map(body -> {
                    if (body.zoneId() == null) {
                        throw new DependencyUnreachableException(Dependency.AVAILABILITY,
                                "Availability answered without zoneId");
                    }
                    return new ResourceAvailability(body.reservable(), new ZoneId(body.zoneId()));
                });
    }

    /** Respuesta de Disponibilidad (src/contracts/api/disponibilidad.openapi.yaml). Se ignoran los demás campos. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record AvailabilityResponse(boolean reservable, UUID zoneId) {
    }
}
