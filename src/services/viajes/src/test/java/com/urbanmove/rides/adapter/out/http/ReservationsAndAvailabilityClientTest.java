package com.urbanmove.rides.adapter.out.http;

import com.urbanmove.rides.application.DependencyUnreachableException;
import com.urbanmove.rides.application.RideAccessDeniedException;
import com.urbanmove.rides.application.port.out.ReservationSnapshot;
import com.urbanmove.rides.application.port.out.ReservationState;
import com.urbanmove.rides.application.port.out.ResourceAvailability;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Lectura de las respuestas de Reservas y Disponibilidad según sus contratos. */
class ReservationsAndAvailabilityClientTest {

    private static final HttpSettings SETTINGS = new HttpSettings(Duration.ofMillis(300), Duration.ofMillis(300), 2,
            Duration.ZERO);
    private static final UUID USER = UUID.fromString("a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c5d");
    private static final UUID RESOURCE = UUID.fromString("f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f");
    private static final UUID ZONE = UUID.fromString("11112222-3333-4444-5555-666677778888");
    private static final ReservationId RESERVATION =
            new ReservationId(UUID.fromString("3d9c1a52-8f0e-4b7a-9c64-2e5f7a8b9c10"));

    private FakeService fake;

    @AfterEach
    void stop() {
        if (fake != null) {
            fake.close();
        }
    }

    @Test
    void readsTheReservation() throws IOException {
        fake = new FakeService("/api/v1/reservations/").answer(200, """
                {"id":"3d9c1a52-8f0e-4b7a-9c64-2e5f7a8b9c10","userId":"%s","resourceId":"%s","zoneId":"%s",
                 "status":"CONFIRMED","createdAt":"2026-12-02T09:00:00Z","expiresAt":"2026-12-02T09:15:00Z",
                 "confirmedAt":"2026-12-02T09:01:00Z","cancelledAt":null}""".formatted(USER, RESOURCE, ZONE));

        assertThat(new ReservationsClient(fake.url(), SETTINGS).find(RESERVATION)).contains(new ReservationSnapshot(
                new UserId(USER), new ResourceId(RESOURCE), new ZoneId(ZONE), ReservationState.CONFIRMED,
                Instant.parse("2026-12-02T09:15:00Z")));
    }

    @Test
    void aReservationOfAnotherUserIsForbidden() throws IOException {
        fake = new FakeService("/api/v1/reservations/").answer(403, "");

        assertThatThrownBy(() -> new ReservationsClient(fake.url(), SETTINGS).find(RESERVATION))
                .isInstanceOf(RideAccessDeniedException.class);
        assertThat(fake.requests()).isEqualTo(1);
    }

    @Test
    void anUnknownReservationIsEmpty() throws IOException {
        fake = new FakeService("/api/v1/reservations/").answer(404, "");

        assertThat(new ReservationsClient(fake.url(), SETTINGS).find(RESERVATION)).isEmpty();
    }

    @Test
    void aReservationWithAnUnknownStatusIsUnreachable() throws IOException {
        fake = new FakeService("/api/v1/reservations/").answer(200, """
                {"userId":"%s","resourceId":"%s","zoneId":"%s","status":"PAUSED","expiresAt":"2026-12-02T09:15:00Z"}"""
                .formatted(USER, RESOURCE, ZONE));

        assertThatThrownBy(() -> new ReservationsClient(fake.url(), SETTINGS).find(RESERVATION))
                .isInstanceOf(DependencyUnreachableException.class)
                .extracting(e -> ((DependencyUnreachableException) e).code()).isEqualTo("RESERVATIONS_UNREACHABLE");
    }

    @Test
    void readsTheAvailability() throws IOException {
        fake = new FakeService("/api/v1/availability/").answer(200, """
                {"resourceId":"%s","reservable":true,"state":"AVAILABLE","zoneId":"%s"}""".formatted(RESOURCE, ZONE));

        assertThat(new AvailabilityClient(fake.url(), SETTINGS).availabilityOf(new ResourceId(RESOURCE)))
                .contains(new ResourceAvailability(true, new ZoneId(ZONE)));
    }

    @Test
    void availabilityDownIsUnreachable() throws IOException {
        fake = new FakeService("/api/v1/availability/").answer(500, "");

        assertThatThrownBy(() -> new AvailabilityClient(fake.url(), SETTINGS).availabilityOf(new ResourceId(RESOURCE)))
                .isInstanceOf(DependencyUnreachableException.class)
                .extracting(e -> ((DependencyUnreachableException) e).code()).isEqualTo("AVAILABILITY_UNREACHABLE");
        assertThat(fake.requests()).isEqualTo(3);
    }
}
