package com.urbanmove.maintenance.application.port.in;

/** Puerto de entrada de eventos: abre una orden cuando se detecta que un recurso necesita mantenimiento. */
public interface MaintenanceNeedHandler {

    enum Result {
        /** Se ha abierto una orden. */
        ORDER_OPENED,
        /** El recurso ya tenía una orden activa: no se abre otra. */
        ALREADY_ACTIVE,
        /** Este evento ya se había tratado. */
        DUPLICATE
    }

    Result handle(MaintenanceNeed need);
}
