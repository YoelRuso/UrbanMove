package com.urbanmove.rides.adapter.in.rest;

import com.urbanmove.rides.domain.Money;
import com.urbanmove.rides.domain.ReservationId;
import com.urbanmove.rides.domain.Ride;
import com.urbanmove.rides.domain.RideStatus;
import com.urbanmove.rides.domain.ZoneId;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Representación de un viaje (esquema {@code Ride} de src/contracts/api/viajes.openapi.yaml). */
record RideResponse(UUID id, UUID userId, UUID resourceId, UUID reservationId, RideStatus status, UUID originZoneId,
                    UUID destinationZoneId, Instant startedAt, Instant finishedAt, Long durationSeconds,
                    MoneyResponse preliminaryCost) {

    static RideResponse from(Ride r) {
        return new RideResponse(r.id().value(), r.userId().value(), r.resourceId().value(),
                r.reservationId().map(ReservationId::value).orElse(null), r.status(), r.originZone().value(),
                r.destinationZone().map(ZoneId::value).orElse(null), r.startedAt(), r.finishedAt().orElse(null),
                r.durationSeconds().orElse(null), r.preliminaryCost().map(MoneyResponse::from).orElse(null));
    }

    record MoneyResponse(BigDecimal amount, String currency) {

        static MoneyResponse from(Money money) {
            return new MoneyResponse(money.amount(), money.currency());
        }
    }
}
