package com.urbanmove.relocation.config;

import com.urbanmove.relocation.application.RelocationService;
import com.urbanmove.relocation.application.port.out.EventPublisher;
import com.urbanmove.relocation.application.port.out.IdempotencyKeys;
import com.urbanmove.relocation.application.port.out.ProcessedEvents;
import com.urbanmove.relocation.application.port.out.RelocationOrderRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class RelocationConfig {

    @Bean
    TransactionalRelocationUseCases relocationUseCases(RelocationOrderRepository orders, IdempotencyKeys keys,
                                                       ProcessedEvents processedEvents, EventPublisher events,
                                                       MeterRegistry registry, Clock clock,
                                                       PlatformTransactionManager txManager) {
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalRelocationUseCases(
                new RelocationService(orders, keys, processedEvents, new MeteredEventPublisher(events, registry), clock),
                new TransactionTemplate(txManager), readOnly);
    }
}
