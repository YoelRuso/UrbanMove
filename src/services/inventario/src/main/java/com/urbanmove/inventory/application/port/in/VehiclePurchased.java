package com.urbanmove.inventory.application.port.in;

import com.urbanmove.inventory.domain.ResourceId;
import com.urbanmove.inventory.domain.ResourceType;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Evento {@code VehiclePurchased} ya traducido por el adaptador de entrada, con solo lo que Inventario
 * necesita. {@code eventId} es la clave de idempotencia (ADR 0002). La zona inicial no se guarda aquí: es
 * de Disponibilidad.
 */
public record VehiclePurchased(UUID eventId, ResourceId resourceId, ResourceType type, String model,
                               Instant purchasedAt) {

    public static final String EVENT_TYPE = "VehiclePurchased";

    public VehiclePurchased {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(resourceId, "resourceId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(purchasedAt, "purchasedAt");
    }
}
