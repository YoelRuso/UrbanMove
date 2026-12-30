package com.urbanmove.telemetry.application;

import com.urbanmove.telemetry.application.exception.TelemetryNotFoundException;
import com.urbanmove.telemetry.application.port.in.InitializeTelemetryCommand;
import com.urbanmove.telemetry.application.port.in.PageQuery;
import com.urbanmove.telemetry.application.port.in.PageResult;
import com.urbanmove.telemetry.application.port.in.RechargeVehicleCommand;
import com.urbanmove.telemetry.application.port.in.RegisterRideCommand;
import com.urbanmove.telemetry.application.port.out.TelemetryRepository;
import com.urbanmove.telemetry.application.service.TelemetryService;
import com.urbanmove.telemetry.domain.event.DomainEvent;
import com.urbanmove.telemetry.domain.event.VehicleBatteryLow;
import com.urbanmove.telemetry.domain.model.Telemetry;
import com.urbanmove.telemetry.domain.policy.BatteryConsumptionPolicy;
import com.urbanmove.telemetry.domain.policy.TelemetryEventPolicy;
import org.junit.jupiter.api.Test;

import java.time.Clock;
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

class TelemetryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");
    private static final UUID RESOURCE = UUID.randomUUID();
    private static final UUID ZONE = UUID.randomUUID();

    private final InMemoryTelemetry repository = new InMemoryTelemetry();
    private final Set<UUID> processed = new HashSet<>();
    private final List<DomainEvent> published = new ArrayList<>();
    private final TelemetryService service = new TelemetryService(repository,
            (eventId, type, at) -> processed.add(eventId), published::add,
            (origin, destination, seconds) -> seconds * 3, new TelemetryEventPolicy(),
            new BatteryConsumptionPolicy(), Clock.fixed(NOW, ZoneOffset.UTC));

    private static RegisterRideCommand ride(UUID eventId, long seconds, Instant at) {
        return new RegisterRideCommand(eventId, RESOURCE, ZONE, ZONE, seconds, at);
    }

    @Test
    void rideOfUnknownResourceCreatesIt() {
        service.registerRide(ride(UUID.randomUUID(), 600, NOW));

        Telemetry saved = service.get(RESOURCE);
        assertThat(saved.getBatteryPercent()).isEqualTo(90);
        assertThat(saved.getAccumulatedDistance()).isEqualTo(1_800);
    }

    @Test
    void repeatedEventIsAppliedOnce() {
        UUID eventId = UUID.randomUUID();

        assertThat(service.registerRide(ride(eventId, 600, NOW))).isTrue();
        assertThat(service.registerRide(ride(eventId, 600, NOW))).isFalse();

        assertThat(service.get(RESOURCE).getBatteryPercent()).isEqualTo(90);
    }

    @Test
    void latePurchaseKeepsWhatIsStored() {
        service.registerRide(ride(UUID.randomUUID(), 600, NOW));

        service.initialize(new InitializeTelemetryCommand(UUID.randomUUID(), RESOURCE, ZONE, NOW.minusSeconds(60)));

        assertThat(service.get(RESOURCE).getBatteryPercent()).isEqualTo(90);
    }

    @Test
    void publishesLowBatteryOnce() {
        service.registerRide(ride(UUID.randomUUID(), 4_800, NOW));
        service.registerRide(ride(UUID.randomUUID(), 60, NOW.plusSeconds(60)));

        assertThat(published).singleElement().isInstanceOf(VehicleBatteryLow.class);
    }

    @Test
    void rechargeOfUnknownResourceFails() {
        var command = new RechargeVehicleCommand(UUID.randomUUID(), RESOURCE, 100, NOW);

        assertThatThrownBy(() -> service.recharge(command)).isInstanceOf(TelemetryNotFoundException.class);
    }

    private static final class InMemoryTelemetry implements TelemetryRepository {

        private final Map<UUID, Telemetry> stored = new HashMap<>();

        @Override
        public Optional<Telemetry> findByResourceId(UUID resourceId) {
            return Optional.ofNullable(stored.get(resourceId));
        }

        @Override
        public PageResult<Telemetry> findWithBatteryAtMost(int threshold, PageQuery page) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void save(Telemetry telemetry) {
            stored.put(telemetry.getResourceId(), telemetry);
        }
    }
}
