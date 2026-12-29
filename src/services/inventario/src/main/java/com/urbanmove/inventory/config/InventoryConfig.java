package com.urbanmove.inventory.config;

import com.urbanmove.inventory.application.InventoryService;
import com.urbanmove.inventory.application.port.out.AssetRepository;
import com.urbanmove.inventory.application.port.out.ProcessedEvents;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;

/** Conecta los puertos con sus adaptadores. Es el único sitio donde Spring toca la aplicación. */
@Configuration(proxyBeanMethods = false)
class InventoryConfig {

    /** Reloj con precisión de microsegundos, la misma que {@code TIMESTAMPTZ} de PostgreSQL. */
    @Bean
    Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }

    @Bean
    TransactionalInventoryUseCases inventoryUseCases(AssetRepository assets, ProcessedEvents processedEvents,
                                                     Clock clock, PlatformTransactionManager txManager) {
        InventoryService service = new InventoryService(assets, processedEvents, clock);
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalInventoryUseCases(service, new TransactionTemplate(txManager), readOnly);
    }
}
