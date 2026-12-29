package com.urbanmove.relocation.application.port.out;

import com.urbanmove.relocation.application.port.in.PageQuery;
import com.urbanmove.relocation.application.port.in.PageResult;
import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationStatus;

import java.util.Optional;
import java.util.UUID;

public interface RelocationOrderRepository {

    boolean insertIfFree(RelocationOrder order);

    Optional<RelocationOrder> findById(UUID id);

    /** Guarda el cambio solo si la orden sigue con el estado y el responsable de {@code read}. */
    boolean updateIfUnchanged(RelocationOrder order, RelocationOrder read);

    PageResult<RelocationOrder> find(Optional<RelocationStatus> status, Optional<UUID> toZoneId, PageQuery page);
}
