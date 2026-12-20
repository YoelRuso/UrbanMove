package com.urbanmove.availability.application.port.out;

import com.urbanmove.availability.application.port.in.PageQuery;
import com.urbanmove.availability.application.port.in.PageResult;
import com.urbanmove.availability.application.port.in.ReservableFilter;
import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ZoneId;

import java.util.Map;
import java.util.Optional;

/** Puerto de salida: dónde se guarda la proyección del estado de los recursos. */
public interface ResourceRepository {

    Optional<Resource> findById(ResourceId id);

    /** @return {@code false} si ya existía un recurso con ese id */
    boolean insert(Resource resource);

    /** Guarda solo si la versión guardada sigue siendo {@link Resource#version()}. */
    boolean updateIfUnchanged(Resource resource);

    /** Recursos en estado reservable, en orden estable para paginar. */
    PageResult<Resource> findReservable(ReservableFilter filter, PageQuery page);

    /** Número de recursos disponibles agrupados por zona (incluye zonas con 0 si ya tuvieron alguno). */
    Map<ZoneId, Long> countAvailableByZone();
}
