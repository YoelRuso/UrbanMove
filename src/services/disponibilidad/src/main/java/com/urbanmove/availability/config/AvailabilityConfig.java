package com.urbanmove.availability.config;

import com.urbanmove.availability.application.AvailabilityService;
import com.urbanmove.availability.application.port.out.ProcessedEvents;
import com.urbanmove.availability.application.port.out.ResourceRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;

/** Conecta los puertos con sus adaptadores. Es el único sitio donde Spring toca la aplicación. */
@Configuration(proxyBeanMethods = false)
class AvailabilityConfig {

    /** Reloj con precisión de microsegundos, la misma que {@code TIMESTAMPTZ} de PostgreSQL. */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    @Bean
    TransactionalAvailabilityUseCases availabilityUseCases(ResourceRepository resources, ProcessedEvents processedEvents,
                                                           AvailabilityMetrics metrics, Clock clock,
                                                           PlatformTransactionManager txManager) {
        AvailabilityService service = new AvailabilityService(resources, processedEvents, clock);
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalAvailabilityUseCases(service, new TransactionTemplate(txManager), readOnly, metrics);
    }
}
