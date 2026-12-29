package com.urbanmove.reservations;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.in.Requester;
import com.urbanmove.reservations.application.port.in.ReservationUseCases;
import com.urbanmove.reservations.application.port.in.Role;
import com.urbanmove.reservations.application.port.out.ResourceAvailability;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import com.urbanmove.reservations.contract.Contracts;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Prueba de humo: el servicio completo (casos de uso, transacción, JPA y outbox) contra PostgreSQL real.
 * Disponibilidad se sustituye por un stub porque aún no existe.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, ReservationSmokeTest.AvailabilityStub.class})
class ReservationSmokeTest {

    @Autowired
    ReservationUseCases useCases;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MeterRegistry meterRegistry;

    @Test
    void createAndCancelWriteReservationAndOutboxEvents() {
        double before = meterRegistry.get("reservations_created_total").tag("service", "reservas").counter().count();
        Requester user = new Requester(new UserId(UUID.randomUUID()), Set.of(Role.USER));
        ResourceId resource = new ResourceId(UUID.randomUUID());
        Reservation reservation = useCases.create(new CreateReservationCommand(user, resource, "smoke-1"));
        useCases.create(new CreateReservationCommand(user, resource, "smoke-1"));
        useCases.cancel(reservation.id(), user);

        assertThat(meterRegistry.get("reservations_created_total").tag("service", "reservas").counter().count())
                .isEqualTo(before + 1.0);

        String status = jdbc.queryForObject("SELECT status FROM reservation WHERE id = ?", String.class,
                reservation.id().value());
        List<String> events = jdbc.queryForList(
                "SELECT type FROM outbox WHERE reservation_id = ?", String.class, reservation.id().value());

        assertThat(status).isEqualTo("CANCELLED");
        assertThat(events).containsExactlyInAnyOrder("VehicleReserved", "ReservationCancelled");

        // El mensaje guardado es el que se publicará: tiene que cumplir el contrato del evento.
        jdbc.query("SELECT type, envelope::text AS envelope FROM outbox WHERE reservation_id = ?",
                (rs, row) -> {
                    Contracts.assertValidEvent(rs.getString("type"), rs.getString("envelope"));
                    return null;
                }, reservation.id().value());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class AvailabilityStub {

        @Bean
        @Primary
        ResourceGateway alwaysAvailable() {
            return resourceId -> Optional.of(new ResourceAvailability(true, new ZoneRef(UUID.fromString("11112222-3333-4444-5555-666677778888"))));
        }
    }
}
