package com.urbanmove.rides.config;

import com.urbanmove.rides.application.RideService;
import com.urbanmove.rides.application.port.in.RideUseCases;
import com.urbanmove.rides.application.port.out.AvailabilityGateway;
import com.urbanmove.rides.application.port.out.EventPublisher;
import com.urbanmove.rides.application.port.out.IdempotencyKeys;
import com.urbanmove.rides.application.port.out.ReservationGateway;
import com.urbanmove.rides.application.port.out.RideRepository;
import com.urbanmove.rides.application.port.out.ZoneGateway;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.Tariff;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;

/** Conecta los puertos con sus adaptadores. Es el único sitio donde Spring toca la aplicación. */
@Configuration(proxyBeanMethods = false)
class RideConfig {

    /**
     * Reloj con precisión de microsegundos, la misma que {@code TIMESTAMPTZ} de PostgreSQL. Así el viaje que
     * devuelve una escritura tiene las mismas horas que cuando se vuelve a leer.
     */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    /** Tarifa por minuto empezado (docs/02-servicios/viajes.md). */
    @Bean
    Tariff tariff(@Value("${urbanmove.rides.tariff.per-minute}") BigDecimal perMinute,
                  @Value("${urbanmove.rides.tariff.currency}") String currency) {
        return new Tariff(new Money(perMinute, currency));
    }

    @Bean
    RideUseCases rideUseCases(RideRepository rides, IdempotencyKeys idempotencyKeys, EventPublisher events,
                              ReservationGateway reservations, AvailabilityGateway availability, ZoneGateway zones,
                              MeterRegistry meterRegistry, Tariff tariff, Clock clock,
                              PlatformTransactionManager txManager) {
        RideService service = new RideService(rides, idempotencyKeys, new MeteredEventPublisher(events, meterRegistry),
                reservations, availability, zones, tariff, clock);
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalRideUseCases(service, new TransactionTemplate(txManager), readOnly);
    }
}
