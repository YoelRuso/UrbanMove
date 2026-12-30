package com.urbanmove.maintenance.config;

import com.urbanmove.maintenance.application.MaintenanceService;
import com.urbanmove.maintenance.application.port.out.EventPublisher;
import com.urbanmove.maintenance.application.port.out.IdempotencyKeys;
import com.urbanmove.maintenance.application.port.out.MaintenanceOrderRepository;
import com.urbanmove.maintenance.application.port.out.ProcessedEvents;
import com.urbanmove.maintenance.application.port.out.VehicleStates;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

/** Conecta los puertos con sus adaptadores. Es el único sitio donde Spring toca la aplicación. */
@Configuration(proxyBeanMethods = false)
class MaintenanceConfig {

    /** Implementa los dos puertos de entrada: el de la API y el de los eventos. */
    @Bean
    TransactionalMaintenanceUseCases maintenanceUseCases(MaintenanceOrderRepository orders,
                                                         IdempotencyKeys idempotencyKeys,
                                                         ProcessedEvents processedEvents, EventPublisher events,
                                                         VehicleStates vehicles, Clock clock,
                                                         PlatformTransactionManager txManager) {
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalMaintenanceUseCases(
                new MaintenanceService(orders, idempotencyKeys, processedEvents, events, vehicles, clock),
                new TransactionTemplate(txManager), readOnly);
    }

    /**
     * Métrica acordada {@code maintenance_orders_open}: órdenes sin empezar. Se cuenta en la base al leerla, así
     * que con varias réplicas todas dan el mismo valor y no hay que sumarlas.
     */
    @Bean
    MeterBinder openOrdersGauge(JdbcClient jdbc) {
        return registry -> Gauge.builder("maintenance_orders_open", jdbc, MaintenanceConfig::countOpenOrders)
                .description("Maintenance orders waiting for the vehicle to be withdrawn")
                .tag("service", "mantenimiento")
                .register(registry);
    }

    private static double countOpenOrders(JdbcClient jdbc) {
        return jdbc.sql("SELECT COUNT(*) FROM maintenance_order WHERE status = 'OPEN'").query(Long.class).single();
    }
}
