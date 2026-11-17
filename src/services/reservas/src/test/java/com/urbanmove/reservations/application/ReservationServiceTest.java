package com.urbanmove.reservations.application;

import com.urbanmove.reservations.application.port.in.CreateReservationCommand;
import com.urbanmove.reservations.application.port.out.EventPublisher;
import com.urbanmove.reservations.application.port.out.ReservationRepository;
import com.urbanmove.reservations.application.port.out.ResourceGateway;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationEvent;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ReservationStatus;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Prueba la aplicación sin Spring: los puertos de salida se sustituyen por dobles en memoria. */
class ReservationServiceTest {

    private final InMemoryReservations reservations = new InMemoryReservations();
    private final InMemoryResources resources = new InMemoryResources();
    private final List<ReservationEvent> events = new ArrayList<>();
    private final EventPublisher publisher = events::add;
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC);
    private final ReservationService service =
            new ReservationService(reservations, resources, publisher, clock, Duration.ofMinutes(15));

    private final CreateReservationCommand command =
            new CreateReservationCommand(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()));

    @Test
    void createAcquiresResourceSavesReservationAndPublishesEvent() {
        ReservationId id = service.create(command);

        assertThat(resources.acquired).contains(command.resourceId());
        assertThat(reservations.findById(id)).map(Reservation::status).contains(ReservationStatus.CREATED);
        assertThat(events).extracting(ReservationEvent::type).containsExactly(ReservationEvent.VEHICLE_RESERVED);
    }

    @Test
    void doesNotCreateReservationWhenResourceIsUnavailable() {
        service.create(command);

        assertThatThrownBy(() -> service.create(command)).isInstanceOf(ResourceUnavailableException.class);
        assertThat(reservations.data).hasSize(1);
    }

    @Test
    void cancelReleasesResource() {
        ReservationId id = service.create(command);

        service.cancel(id);

        assertThat(reservations.findById(id)).map(Reservation::status).contains(ReservationStatus.CANCELLED);
        assertThat(resources.acquired).doesNotContain(command.resourceId());
        assertThat(events).extracting(ReservationEvent::type).endsWith(ReservationEvent.RESERVATION_CANCELLED);
    }

    @Test
    void failsWhenReservationDoesNotExist() {
        assertThatThrownBy(() -> service.confirm(ReservationId.newId()))
                .isInstanceOf(ReservationNotFoundException.class);
    }

    private static final class InMemoryReservations implements ReservationRepository {
        final Map<ReservationId, Reservation> data = new HashMap<>();

        @Override
        public void save(Reservation reservation) {
            data.put(reservation.id(), reservation);
        }

        @Override
        public Optional<Reservation> findById(ReservationId id) {
            return Optional.ofNullable(data.get(id));
        }
    }

    private static final class InMemoryResources implements ResourceGateway {
        final Set<ResourceId> acquired = new HashSet<>();

        @Override
        public boolean acquire(ResourceId resourceId) {
            return acquired.add(resourceId);
        }

        @Override
        public void release(ResourceId resourceId) {
            acquired.remove(resourceId);
        }
    }
}
