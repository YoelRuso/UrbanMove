package com.urbanmove.rides.adapter.out.http;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.DependencyUnreachableException.Dependency;
import com.urbanmove.rides.application.port.out.ZoneGateway;
import com.urbanmove.rides.application.port.out.ZoneInfo;
import com.urbanmove.rides.domain.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Adaptador de salida HTTP hacia el Catálogo de zonas: {@code GET /api/v1/zones/{zoneId}}, para validar la zona
 * de destino al finalizar. Mientras Zonas no exista, en local se usa {@code dev/zonas_falsa.py}.
 */
@Component
class ZonesClient implements ZoneGateway {

    private final DownstreamGet get;

    ZonesClient(@Value("${urbanmove.zones.base-url}") String baseUrl, HttpSettings settings) {
        this.get = new DownstreamGet(Dependency.ZONES, baseUrl, settings);
    }

    @Override
    public Optional<ZoneInfo> find(ZoneId id) {
        return get.get("/api/v1/zones/{zoneId}", id.value(), ZoneResponse.class,
                        () -> new DependencyUnreachableException(Dependency.ZONES, "Zones refused the request"))
                .map(body -> {
                    if (body.id() == null || body.parkingAllowed() == null) {
                        throw new DependencyUnreachableException(Dependency.ZONES,
                                "Zones answered a zone that does not follow its contract");
                    }
                    return new ZoneInfo(new ZoneId(body.id()), body.parkingAllowed());
                });
    }

    /** Zona según src/contracts/api/zonas.openapi.yaml. Se ignoran los campos que no se usan. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ZoneResponse(UUID id, Boolean parkingAllowed) {
    }
}
