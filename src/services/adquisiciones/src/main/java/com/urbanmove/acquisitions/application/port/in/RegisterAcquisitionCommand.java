package com.urbanmove.acquisitions.application.port.in;

import com.urbanmove.acquisitions.domain.ResourceType;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Datos de una compra. Sin {@code purchasedAt} se toma la hora actual. */
public record RegisterAcquisitionCommand(Requester requester, ResourceType resourceType, String model, int quantity,
                                         UUID initialZoneId, Optional<Instant> purchasedAt, String idempotencyKey) {
}
