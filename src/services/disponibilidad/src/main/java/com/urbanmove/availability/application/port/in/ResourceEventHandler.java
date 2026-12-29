package com.urbanmove.availability.application.port.in;

/** Caso de uso de escritura: aplicar un evento al estado operativo del recurso. */
public interface ResourceEventHandler {

    /**
     * Aplica el evento una sola vez.
     *
     * @return {@code false} si ya se había tratado ese {@code eventId} y se descarta
     * @throws com.urbanmove.availability.domain.InvalidTransitionException si el estado actual no lo permite
     * @throws com.urbanmove.availability.application.ResourceNotFoundException si el recurso no existe
     * @throws com.urbanmove.availability.application.ConcurrentResourceUpdateException si otro evento del mismo
     *         recurso lo cambió a la vez; reintentar el mensaje lo resuelve
     */
    boolean handle(ResourceEvent event);
}
