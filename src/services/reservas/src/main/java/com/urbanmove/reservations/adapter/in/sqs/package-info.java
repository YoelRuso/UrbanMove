/**
 * Adaptador de entrada de eventos (ReservationListener): listener SQS idempotente que traduce mensajes
 * en llamadas a {@link com.urbanmove.reservations.application.port.in.ReservationUseCases}.
 *
 * <p>Reservas consume {@code RideStarted} para pasar la reserva a {@code USED} (ficha de Reservas, §6). El
 * consumidor aún no está implementado: este paquete solo marca el sitio del adaptador.
 */
package com.urbanmove.reservations.adapter.in.sqs;
