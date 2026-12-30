package com.urbanmove.incidents.config;

import com.urbanmove.incidents.application.IncidentService;
import com.urbanmove.incidents.application.port.in.IncidentUseCases;
import com.urbanmove.incidents.application.port.out.EventPublisher;
import com.urbanmove.incidents.application.port.out.IdempotencyKeys;
import com.urbanmove.incidents.application.port.out.IncidentRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class IncidentConfig {

    @Bean
    IncidentUseCases incidentUseCases(IncidentRepository incidents, IdempotencyKeys idempotencyKeys,
                                      EventPublisher events, MeterRegistry registry, Clock clock,
                                      PlatformTransactionManager txManager) {
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalIncidentUseCases(
                new IncidentService(incidents, idempotencyKeys, new MeteredEventPublisher(events, registry), clock),
                new TransactionTemplate(txManager), readOnly);
    }
}
