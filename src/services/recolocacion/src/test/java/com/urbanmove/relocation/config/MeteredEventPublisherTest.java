package com.urbanmove.relocation.config;

import com.urbanmove.relocation.domain.DomainEvent;
import com.urbanmove.relocation.domain.RelocationOrder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MeteredEventPublisherTest {

    @Test
    void countsOnlyCommittedCompletions() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        List<DomainEvent> published = new ArrayList<>();
        MeteredEventPublisher publisher = new MeteredEventPublisher(published::add, registry);
        var counter = registry.get("relocation_orders_completed_total").tag("service", "recolocacion").counter();
        TransactionSynchronizationManager.initSynchronization();
        try {
            publisher.publish(event(RelocationOrder.ORDER_CREATED));
            publisher.publish(event(RelocationOrder.ORDER_COMPLETED));
            publisher.publish(event(RelocationOrder.VEHICLE_RELOCATED));
            assertThat(published).hasSize(3);
            assertThat(counter.count()).isZero();
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            assertThat(counter.count()).isEqualTo(1);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static DomainEvent event(String type) {
        return new DomainEvent(type, UUID.randomUUID(), Instant.EPOCH, Map.of());
    }
}
