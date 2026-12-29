package com.urbanmove.reservations.adapter.out.outbox;

import com.urbanmove.reservations.contract.Contracts;
import com.urbanmove.reservations.domain.Reservation;
import com.urbanmove.reservations.domain.ReservationEvent;
import com.urbanmove.reservations.domain.ResourceId;
import com.urbanmove.reservations.domain.UserId;
import com.urbanmove.reservations.domain.ZoneRef;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los eventos que escribe Reservas en el outbox cumplen su JSON Schema de src/contracts/events. */
class EventEnvelopeContractTest {

    private static final Instant NOW = Instant.parse("2026-12-02T09:15:30Z");
    private final JsonMapper json = JsonMapper.builder().build();
    private final Reservation reservation = Reservation.create(new UserId(UUID.randomUUID()),
            new ResourceId(UUID.randomUUID()), new ZoneRef(UUID.randomUUID()), NOW, Duration.ofMinutes(15));

    @ParameterizedTest
    @ValueSource(strings = {ReservationEvent.VEHICLE_RESERVED, ReservationEvent.RESERVATION_CANCELLED,
            ReservationEvent.RESERVATION_EXPIRED})
    void envelopeMatchesTheEventContract(String type) {
        UUID correlationId = UUID.randomUUID();
        EventEnvelope envelope = EventEnvelope.of(ReservationEvent.of(type, reservation, NOW), UUID.randomUUID(),
                correlationId);

        String message = json.writeValueAsString(envelope);

        Contracts.assertValidEvent(type, message);
        JsonNode node = json.readTree(message);
        assertThat(node.get("source").asString()).isEqualTo("reservas");
        assertThat(node.get("correlationId").asString()).isEqualTo(correlationId.toString());
        assertThat(node.get("payload").get("reservationId").asString())
                .isEqualTo(reservation.id().value().toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {ReservationEvent.RESERVATION_CANCELLED, ReservationEvent.RESERVATION_EXPIRED})
    void onlyVehicleReservedCarriesExpiresAt(String type) {
        String message = json.writeValueAsString(
                EventEnvelope.of(ReservationEvent.of(type, reservation, NOW), UUID.randomUUID(), UUID.randomUUID()));

        assertThat(json.readTree(message).get("payload").has("expiresAt")).isFalse();
    }

    @org.junit.jupiter.api.Test
    void theValidatorRejectsAnEventThatBreaksItsContract() {
        // Un ReservationCancelled no cumple el esquema de VehicleReserved: otro eventType y sin expiresAt.
        String cancelled = json.writeValueAsString(EventEnvelope.of(
                ReservationEvent.of(ReservationEvent.RESERVATION_CANCELLED, reservation, NOW), UUID.randomUUID(),
                UUID.randomUUID()));

        assertThatThrownBy(() -> Contracts.assertValidEvent(ReservationEvent.VEHICLE_RESERVED, cancelled))
                .isInstanceOf(AssertionError.class);
    }
}
