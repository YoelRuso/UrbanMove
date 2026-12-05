package com.urbanmove.rides.adapter.out.outbox;

import com.urbanmove.rides.contract.Contracts;
import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.ResourceId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideEvent;
import com.urbanmove.rides.domain.Tariff;
import com.urbanmove.rides.domain.UserId;
import com.urbanmove.rides.domain.ZoneId;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Los eventos que escribe Viajes en el outbox cumplen su JSON Schema de src/contracts/events. */
class EventEnvelopeContractTest {

    private static final Instant START = Instant.parse("2026-12-02T09:03:30Z");
    private static final Tariff TARIFF = new Tariff(new Money(new BigDecimal("0.20"), "EUR"));

    private final JsonMapper json = JsonMapper.builder().build();

    private Ride ride(Optional<ReservationId> reservation) {
        return Ride.start(new UserId(UUID.randomUUID()), new ResourceId(UUID.randomUUID()), reservation,
                new ZoneId(UUID.randomUUID()), START);
    }

    private String message(RideEvent event, UUID correlationId) {
        return json.writeValueAsString(EventEnvelope.of(event, UUID.randomUUID(), correlationId));
    }

    @Test
    void rideStartedWithReservationMatchesItsContract() {
        Ride ride = ride(Optional.of(new ReservationId(UUID.randomUUID())));
        UUID correlationId = UUID.randomUUID();

        String message = message(RideEvent.started(ride), correlationId);

        Contracts.assertValidEvent("RideStarted", message);
        JsonNode node = json.readTree(message);
        assertThat(node.get("source").asString()).isEqualTo("viajes");
        assertThat(node.get("correlationId").asString()).isEqualTo(correlationId.toString());
        assertThat(node.get("occurredAt").asString()).isEqualTo("2026-12-02T09:03:30Z");
        assertThat(node.get("payload").get("reservationId").asString())
                .isEqualTo(ride.reservationId().orElseThrow().value().toString());
    }

    @Test
    void rideStartedWithoutReservationCarriesANullReservation() {
        String message = message(RideEvent.started(ride(Optional.empty())), UUID.randomUUID());

        Contracts.assertValidEvent("RideStarted", message);
        JsonNode payload = json.readTree(message).get("payload");
        assertThat(payload.has("reservationId")).as("el contrato lo exige aunque sea null").isTrue();
        assertThat(payload.get("reservationId").isNull()).isTrue();
    }

    @Test
    void rideFinishedMatchesItsContract() {
        Ride ride = ride(Optional.empty());
        ride.finish(new ZoneId(UUID.randomUUID()), START.plusSeconds(720), TARIFF);

        String message = message(RideEvent.finished(ride), UUID.randomUUID());

        Contracts.assertValidEvent("RideFinished", message);
        JsonNode node = json.readTree(message);
        assertThat(node.get("occurredAt").asString()).isEqualTo("2026-12-02T09:15:30Z");
        assertThat(node.get("payload").get("durationSeconds").asLong()).isEqualTo(720);
        assertThat(node.get("payload").get("preliminaryCost").get("amount").decimalValue())
                .isEqualByComparingTo("2.40");
        assertThat(node.get("payload").get("preliminaryCost").get("currency").asString()).isEqualTo("EUR");
    }

    @Test
    void theValidatorRejectsAnEventThatBreaksItsContract() {
        String started = message(RideEvent.started(ride(Optional.empty())), UUID.randomUUID());

        assertThatThrownBy(() -> Contracts.assertValidEvent("RideFinished", started))
                .isInstanceOf(AssertionError.class);
    }
}
