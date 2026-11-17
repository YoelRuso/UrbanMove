package com.urbanmove.reservations;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba de humo del spike: el servicio completo (casos de uso, transacción, JPA y outbox) contra
 * PostgreSQL real. Disponibilidad se sustituye por un stub porque su contrato sigue PENDIENTE (ficha §7).
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, ReservationSmokeTest.AvailabilityStub.class})
class ReservationSmokeTest {

    @Autowired
    ReservationUseCases useCases;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void createAndCancelWriteReservationAndOutboxEvents() {
        ReservationId id = useCases.create(
                new CreateReservationCommand(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID())));
        useCases.cancel(id);

        String status = jdbc.queryForObject("SELECT status FROM reservation WHERE id = ?", String.class, id.value());
        List<String> events = jdbc.queryForList(
                "SELECT type FROM outbox WHERE reservation_id = ?", String.class, id.value());

        assertThat(status).isEqualTo("CANCELLED");
        assertThat(events).containsExactlyInAnyOrder("VehicleReserved", "ReservationCancelled");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class AvailabilityStub {

        @Bean
        @Primary
        ResourceGateway alwaysAvailable() {
            return new ResourceGateway() {
                @Override
                public boolean acquire(ResourceId resourceId) {
                    return true;
                }

                @Override
                public void release(ResourceId resourceId) {
                }
            };
        }
    }
}
