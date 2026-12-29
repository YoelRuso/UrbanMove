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

    boolean updateIfStatus(RelocationOrder order, RelocationStatus expected);

    PageResult<RelocationOrder> find(Optional<RelocationStatus> status, Optional<UUID> toZoneId, PageQuery page);
}
