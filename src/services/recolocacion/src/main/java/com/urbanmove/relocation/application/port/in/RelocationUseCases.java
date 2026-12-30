package com.urbanmove.relocation.application.port.in;

import com.urbanmove.relocation.domain.RelocationOrder;
import com.urbanmove.relocation.domain.RelocationStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RelocationUseCases {

    RelocationOrder create(CreateOrderCommand command);

    RelocationOrder get(UUID id, Requester requester);

    PageResult<RelocationOrder> list(Optional<RelocationStatus> status, Optional<UUID> toZoneId, PageQuery page,
                                      Requester requester);

    RelocationOrder assign(UUID id, Optional<UUID> assigneeId, Requester requester);

    RelocationOrder start(UUID id, Requester requester);

    RelocationOrder complete(UUID id, List<UUID> resourceIds, Requester requester);

    RelocationOrder cancel(UUID id, Requester requester);
}
