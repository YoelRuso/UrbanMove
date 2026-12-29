package com.urbanmove.inventory.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Un recurso de movilidad visto como activo: tipo, modelo, fecha de compra y estado administrativo
 * (docs/02-servicios/inventario-de-recursos.md). No sabe nada del estado operativo ni de la zona: eso es de
 * Disponibilidad.
 */
public record Asset(ResourceId id, ResourceType type, String model, Instant purchasedAt,
                    AdministrativeStatus administrativeStatus, Instant registeredAt) {

    public Asset {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(purchasedAt, "purchasedAt");
        Objects.requireNonNull(administrativeStatus, "administrativeStatus");
        Objects.requireNonNull(registeredAt, "registeredAt");
        if (model.isBlank()) {
            throw new IllegalArgumentException("model must not be blank");
        }
    }

    /** Alta por {@code VehiclePurchased}: el activo entra como {@link AdministrativeStatus#ACTIVE}. */
    public static Asset purchased(ResourceId id, ResourceType type, String model, Instant purchasedAt,
                                  Instant registeredAt) {
        return new Asset(id, type, model, purchasedAt, AdministrativeStatus.ACTIVE, registeredAt);
    }
}
