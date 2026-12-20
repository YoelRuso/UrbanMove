package com.urbanmove.reservations.adapter.out.http;

import com.urbanmove.reservations.adapter.out.http.AvailabilityCircuitBreaker.State;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Prueba la máquina de estados y la ventana deslizante del circuit breaker. */
class AvailabilityCircuitBreakerTest {

    private static final Instant START = Instant.parse("2026-12-16T10:00:00Z");

    @Test
    void doesNotOpenBeforeWindowIsFullOrBelowThreshold() {
        MutableClock clock = new MutableClock(START);
        AvailabilityCircuitBreaker breaker = new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10), clock);

        for (int i = 0; i < 4; i++) {
            assertThat(breaker.tryAcquire()).isTrue();
            breaker.recordFailure();
        }
        assertThat(breaker.state()).isEqualTo(State.CLOSED);

        for (int i = 0; i < 6; i++) {
            assertThat(breaker.tryAcquire()).isTrue();
            breaker.recordSuccess();
        }
        assertThat(breaker.state()).isEqualTo(State.CLOSED);
    }

    @Test
    void opensAtFiftyPercentOverTenCallsAndBlocksUntilWaitElapses() {
        MutableClock clock = new MutableClock(START);
        AvailabilityCircuitBreaker breaker = new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10), clock);

        for (int i = 0; i < 5; i++) {
            assertThat(breaker.tryAcquire()).isTrue();
            breaker.recordSuccess();
        }
        for (int i = 0; i < 5; i++) {
            assertThat(breaker.tryAcquire()).isTrue();
            breaker.recordFailure();
        }

        assertThat(breaker.state()).isEqualTo(State.OPEN);
        assertThat(breaker.tryAcquire()).isFalse();

        clock.advance(Duration.ofSeconds(9));
        assertThat(breaker.tryAcquire()).isFalse();
    }

    @Test
    void allowsSingleProbeAfterWaitAndClosesOnSuccess() {
        MutableClock clock = new MutableClock(START);
        AvailabilityCircuitBreaker breaker = openBreaker(clock);

        clock.advance(Duration.ofSeconds(10));
        assertThat(breaker.tryAcquire()).isTrue();
        assertThat(breaker.state()).isEqualTo(State.HALF_OPEN);
        assertThat(breaker.tryAcquire()).as("una sola sonda en semiabierto").isFalse();

        breaker.recordSuccess();

        assertThat(breaker.state()).isEqualTo(State.CLOSED);
        assertThat(breaker.tryAcquire()).isTrue();
        breaker.recordFailure();
        assertThat(breaker.state()).as("la ventana arranca limpia tras cerrar").isEqualTo(State.CLOSED);
    }

    @Test
    void reopensIfProbeFails() {
        MutableClock clock = new MutableClock(START);
        AvailabilityCircuitBreaker breaker = openBreaker(clock);

        clock.advance(Duration.ofSeconds(10));
        assertThat(breaker.tryAcquire()).isTrue();
        breaker.recordFailure();

        assertThat(breaker.state()).isEqualTo(State.OPEN);
        assertThat(breaker.tryAcquire()).isFalse();

        clock.advance(Duration.ofSeconds(10));
        assertThat(breaker.tryAcquire()).isTrue();
        assertThat(breaker.state()).isEqualTo(State.HALF_OPEN);
    }

    @Test
    void slidingWindowDropsOldFailures() {
        MutableClock clock = new MutableClock(START);
        AvailabilityCircuitBreaker breaker = new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10), clock);

        for (int i = 0; i < 4; i++) {
            breaker.tryAcquire();
            breaker.recordFailure();
        }
        for (int i = 0; i < 10; i++) {
            breaker.tryAcquire();
            breaker.recordSuccess();
        }
        for (int i = 0; i < 4; i++) {
            breaker.tryAcquire();
            breaker.recordFailure();
        }

        assertThat(breaker.state()).isEqualTo(State.CLOSED);
    }

    private static AvailabilityCircuitBreaker openBreaker(MutableClock clock) {
        AvailabilityCircuitBreaker breaker = new AvailabilityCircuitBreaker(10, 50, Duration.ofSeconds(10), clock);
        for (int i = 0; i < 10; i++) {
            breaker.tryAcquire();
            breaker.recordFailure();
        }
        return breaker;
    }

    private static final class MutableClock extends Clock {

        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration delta) {
            this.current = this.current.plus(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
