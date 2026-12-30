package com.urbanmove.maintenance.application.port.out;

import com.urbanmove.maintenance.application.port.in.PageQuery;
import com.urbanmove.maintenance.application.port.in.PageResult;
import com.urbanmove.maintenance.domain.MaintenanceOrder;
import com.urbanmove.maintenance.domain.MaintenanceStatus;

import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: dónde se guardan las órdenes con sus tareas. */
public interface MaintenanceOrderRepository {

    /** Guarda una orden nueva. Devuelve {@code false} si el recurso ya tiene una activa. */
    boolean insertIfNoneActive(MaintenanceOrder order);

    Optional<MaintenanceOrder> findById(UUID id);

    PageResult<MaintenanceOrder> find(Optional<MaintenanceStatus> status, Optional<UUID> resourceId, PageQuery page);

    /** Guarda los cambios. Devuelve {@code false} si otra petición la cambió desde que se leyó. */
    boolean update(MaintenanceOrder order);
}
