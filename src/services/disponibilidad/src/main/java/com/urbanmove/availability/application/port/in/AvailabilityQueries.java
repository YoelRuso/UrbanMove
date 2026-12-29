package com.urbanmove.availability.application.port.in;

import com.urbanmove.availability.domain.Resource;
import com.urbanmove.availability.domain.ResourceId;

/** Casos de uso de lectura. Disponibilidad no tiene escrituras por API: el estado cambia solo por eventos. */
public interface AvailabilityQueries {

    /** Recursos reservables, filtrados por zona y tipo. Rol {@code USER}. */
    PageResult<Resource> listReservable(ReservableFilter filter, PageQuery page, Requester requester);

    /** Estado de un recurso. Roles {@code USER} y {@code SYSTEM}. Lo llaman Reservas y Viajes. */
    Resource get(ResourceId id, Requester requester);
}
