package com.urbanmove.telemetry.config;

import com.urbanmove.telemetry.application.port.out.DistanceEstimator;
import com.urbanmove.telemetry.application.port.out.EventPublisher;
import com.urbanmove.telemetry.application.port.out.ProcessedEvents;
import com.urbanmove.telemetry.application.port.out.TelemetryRepository;
import com.urbanmove.telemetry.application.service.TelemetryService;
import com.urbanmove.telemetry.domain.policy.BatteryConsumptionPolicy;
import com.urbanmove.telemetry.domain.policy.TelemetryEventPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;

/** Conecta los puertos con sus adaptadores. */
@Configuration(proxyBeanMethods = false)
class TelemetryConfig {

    /** Reloj con la precisión de {@code TIMESTAMPTZ} de PostgreSQL. */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    @Bean
    TransactionalTelemetryUseCases telemetryUseCases(TelemetryRepository repository,
                                                     ProcessedEvents processedEvents,
                                                     EventPublisher publisher, DistanceEstimator distances,
                                                     Clock clock, PlatformTransactionManager txManager) {
        TelemetryService service = new TelemetryService(repository, processedEvents, publisher, distances,
                new TelemetryEventPolicy(), new BatteryConsumptionPolicy(), clock);
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalTelemetryUseCases(service, service, new TransactionTemplate(txManager), readOnly);
    }
}
