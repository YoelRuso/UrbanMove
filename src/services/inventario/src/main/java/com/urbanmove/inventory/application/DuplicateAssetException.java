package com.urbanmove.inventory.application;

import com.urbanmove.inventory.domain.ResourceId;

import java.util.UUID;

/**
 * Llega un {@code VehiclePurchased} con otro {@code eventId} para un recurso que ya existe. No es un evento
 * repetido (eso se descarta sin error), sino un error del productor: el mensaje falla y acaba en la DLQ.
 */
public class DuplicateAssetException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DuplicateAssetException(ResourceId id, UUID eventId) {
        super("Asset " + id.value() + " already exists; VehiclePurchased " + eventId + " rejected");
    }
}
