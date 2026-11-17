package com.urbanmove.reservations.adapter.in.rest;

import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adaptador de entrada REST. Solo depende del puerto {@link ReservationUseCases}.
 *
 * <p>PENDIENTE (ficha de Reservas, §4, y docs/06-estandares/api.md): rutas, payloads, códigos de
 * respuesta, formato de errores y validación del JWT.
 */
@RestController
class ReservationController {

    private final ReservationUseCases useCases;

    ReservationController(ReservationUseCases useCases) {
        this.useCases = useCases;
    }
}
