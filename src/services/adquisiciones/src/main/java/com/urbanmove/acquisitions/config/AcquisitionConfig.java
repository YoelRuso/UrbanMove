package com.urbanmove.acquisitions.config;

import com.urbanmove.acquisitions.application.AcquisitionService;
import com.urbanmove.acquisitions.application.port.in.AcquisitionUseCases;
import com.urbanmove.acquisitions.application.port.out.AcquisitionRepository;
import com.urbanmove.acquisitions.application.port.out.EventPublisher;
import com.urbanmove.acquisitions.application.port.out.IdempotencyKeys;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

/** Conecta los puertos con sus adaptadores. Es el único sitio donde Spring toca la aplicación. */
@Configuration(proxyBeanMethods = false)
class AcquisitionConfig {

    @Bean
    AcquisitionUseCases acquisitionUseCases(AcquisitionRepository acquisitions, IdempotencyKeys idempotencyKeys,
                                            EventPublisher events, Clock clock,
                                            PlatformTransactionManager txManager) {
        TransactionTemplate readOnly = new TransactionTemplate(txManager);
        readOnly.setReadOnly(true);
        return new TransactionalAcquisitionUseCases(
                new AcquisitionService(acquisitions, idempotencyKeys, events, clock),
                new TransactionTemplate(txManager), readOnly);
    }
}
