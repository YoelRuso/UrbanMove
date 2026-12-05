package com.urbanmove.inventory.application.port.in;

/** Caso de uso de escritura: dar de alta el activo de un {@code VehiclePurchased}. */
public interface PurchaseHandler {

    /**
     * Registra el activo una sola vez.
     *
     * @return {@code false} si ya se había tratado ese {@code eventId} y se descarta
     * @throws com.urbanmove.inventory.application.DuplicateAssetException si el recurso ya existía por otro
     *         evento: no es un repetido, sino un error del productor
     */
    boolean handle(VehiclePurchased event);
}
