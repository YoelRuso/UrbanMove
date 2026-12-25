package com.urbanmove.reservations.config;

import com.urbanmove.reservations.application.ReservationService;
import com.urbanmove.reservations.application.RideStartedService;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.application.port.in.RideEventHandler;
import com.urbanmove.reservations.application.port.out.ProcessedEvents;
import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.application.port.out.IdempotencyKeys;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;

/** Conecta los puertos con sus adaptadores. Es el único sitio donde Spring toca la aplicación. */
@Configuration(proxyBeanMethods = false)
class ReservationConfig {

    /**
     * Reloj con precisión de microsegundos, la misma que {@code TIMESTAMPTZ} de PostgreSQL. Así la
     * reserva que devuelve una escritura tiene las mismas horas que cuando se vuelve a leer.
     */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    @Bean
    RideEventHandler rideEventHandler(ReservationRepository reservations, ProcessedEvents processedEvents,
                                      Clock clock, PlatformTransactionManager txManager) {
        RideStartedService service = new RideStartedService(reservations, processedEvents, clock);
        TransactionTemplate tx = new TransactionTemplate(txManager);
        return (eventId, reservation, resource) ->
                tx.execute(status -> service.rideStarted(eventId, reservation, resource));
    }

    @Bean
    ReservationUseCases reservationUseCases(ReservationRepository reservations, ResourceGateway resources,
                                            EventPublisher events, IdempotencyKeys idempotencyKeys,
                                            MeterRegistry meterRegistry, Clock clock,
                                            PlatformTransactionManager txManager,
                                            @Value("${urbanmove.reservations.validity}") Duration validity) {
        ReservationService service = new ReservationService(reservations, resources,
                new MeteredEventPublisher(events, meterRegistry), idempotencyKeys, clock, validity);
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalReservationUseCases(service, new TransactionTemplate(txManager), readOnly);
    }
}
