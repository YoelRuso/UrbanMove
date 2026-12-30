package com.urbanmove.maintenance.application.port.in;

import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceStatus;
import com.urbanmove.maintenance.domain.MaintenanceType;
import com.urbanmove.maintenance.domain.UserId;

import java.util.Optional;
import java.util.UUID;

/** Puerto de entrada de la app de mantenimiento. Todo exige MAINTENANCE o ADMIN. */
public interface MaintenanceUseCases {

    /** Abre una orden a mano. Repetir la misma clave devuelve la orden original. */
    MaintenanceOrder open(UUID resourceId, MaintenanceType type, String idempotencyKey, Requester requester);

    MaintenanceOrder get(UUID id, Requester requester);

    /** De la más reciente a la más antigua. */
    PageResult<MaintenanceOrder> list(Optional<MaintenanceStatus> status, Optional<UUID> resourceId, PageQuery page,
                                      Requester requester);

    /** Sin {@code assignee}, se la queda quien hace la petición. */
    MaintenanceOrder assign(UUID id, Optional<UserId> assignee, Requester requester);

    MaintenanceOrder withdraw(UUID id, Requester requester);

    MaintenanceOrder startTask(UUID id, MaintenanceType type, Requester requester);

    MaintenanceOrder finishTask(UUID id, UUID taskId, Optional<String> notes, Requester requester);

    MaintenanceOrder returnToService(UUID id, UUID zoneId, Requester requester);

    MaintenanceOrder cancel(UUID id, Requester requester);
}
