package com.urbanmove.acquisitions.application.port.in;

import com.urbanmove.acquisitions.domain.Acquisition;

import java.util.UUID;

/** Puerto de entrada: lo que se puede hacer con las compras. Todo exige MAINTENANCE o ADMIN. */
public interface AcquisitionUseCases {

    /** Registra una compra y anuncia cada recurso. Repetir la misma clave devuelve la compra original. */
    Acquisition register(RegisterAcquisitionCommand command);

    Acquisition get(UUID id, Requester requester);

    /** De la más reciente a la más antigua. */
    PageResult<Acquisition> list(PageQuery page, Requester requester);
}
