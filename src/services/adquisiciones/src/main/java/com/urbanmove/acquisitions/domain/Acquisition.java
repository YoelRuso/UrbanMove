package com.urbanmove.acquisitions.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Compra o incorporación de uno o varios recursos iguales. Aquí nace el identificador de cada recurso, el que
 * usan después Inventario, Disponibilidad y los demás servicios.
 */
public record Acquisition(UUID id, ResourceType resourceType, String model, UUID initialZoneId, Instant purchasedAt,
                          UserId registeredBy, Instant registeredAt, List<UUID> resourceIds) {

    public static final int MAX_QUANTITY = 100;
    public static final int MAX_MODEL_LENGTH = 100;
    public static final String VEHICLE_PURCHASED = "VehiclePurchased";

    public Acquisition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(resourceType, "resourceType");
        Objects.requireNonNull(initialZoneId, "initialZoneId");
        Objects.requireNonNull(purchasedAt, "purchasedAt");
        Objects.requireNonNull(registeredBy, "registeredBy");
        Objects.requireNonNull(registeredAt, "registeredAt");
        resourceIds = List.copyOf(resourceIds);
        if (model == null || model.isBlank() || model.length() > MAX_MODEL_LENGTH) {
            throw new IllegalArgumentException("model must have between 1 and " + MAX_MODEL_LENGTH + " characters");
        }
        if (resourceIds.isEmpty() || resourceIds.size() > MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity must be between 1 and " + MAX_QUANTITY);
        }
        if (purchasedAt.isAfter(registeredAt)) {
            throw new IllegalArgumentException("purchasedAt must not be in the future");
        }
    }

    /** Registra la compra de {@code quantity} recursos y les da identificador. */
    public static Acquisition register(ResourceType type, String model, int quantity, UUID initialZoneId,
                                       Instant purchasedAt, UserId registeredBy, Instant now) {
        if (quantity < 1 || quantity > MAX_QUANTITY) {
            throw new IllegalArgumentException("quantity must be between 1 and " + MAX_QUANTITY);
        }
        return new Acquisition(UUID.randomUUID(), type, model, initialZoneId, toMicros(purchasedAt),
                registeredBy, now,
                Stream.generate(UUID::randomUUID).limit(quantity).toList());
    }

    /** Si se registró con estos mismos datos. Sin fecha de compra se tomó la de registro. */
    public boolean wasRequestedWith(ResourceType type, String requestedModel, int quantity, UUID zoneId,
                                    Optional<Instant> requestedAt) {
        return resourceType == type && model.equals(requestedModel) && resourceIds.size() == quantity
                && initialZoneId.equals(zoneId)
                && purchasedAt.equals(requestedAt.map(Acquisition::toMicros).orElse(registeredAt));
    }

    /** La base guarda microsegundos: con más precisión, la compra leída no sería igual que la registrada. */
    private static Instant toMicros(Instant instant) {
        return instant.truncatedTo(ChronoUnit.MICROS);
    }

    /** Un {@code VehiclePurchased} por recurso: Inventario y Disponibilidad dan de alta cada uno por separado. */
    public List<DomainEvent> purchaseEvents() {
        return resourceIds.stream().map(this::purchaseEvent).toList();
    }

    private DomainEvent purchaseEvent(UUID resourceId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("resourceId", resourceId);
        payload.put("resourceType", resourceType);
        payload.put("model", model);
        payload.put("purchasedAt", purchasedAt);
        payload.put("initialZoneId", initialZoneId);
        return new DomainEvent(VEHICLE_PURCHASED, resourceId, registeredAt, payload);
    }
}
