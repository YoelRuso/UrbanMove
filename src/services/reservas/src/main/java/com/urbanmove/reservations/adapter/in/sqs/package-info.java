/**
 * Adaptador de entrada de eventos (ReservationListener): listener SQS idempotente que traduce mensajes
 * en llamadas a {@link com.urbanmove.reservations.application.port.in.ReservationUseCases}.
 *
 * <p>PENDIENTE (ficha de Reservas, §6): decidir qué eventos consume Reservas. Hasta entonces este
 * paquete solo marca el sitio del adaptador y no se añade la dependencia de SQS.
 */
package com.urbanmove.reservations.adapter.in.sqs;
