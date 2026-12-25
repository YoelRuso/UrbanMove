package com.urbanmove.reservations.adapter.out.outbox;

/** Envía un mensaje ya montado al bus de eventos. Separado de SNS para probar el relay sin AWS. */
interface BusPublisher {

    /**
     * @param eventType nombre del evento, que viaja también como atributo para los filtros de suscripción
     * @param envelope  el sobre común en JSON, tal como se guardó en el outbox
     */
    void publish(String eventType, String envelope);
}
