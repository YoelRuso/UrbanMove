package com.urbanmove.maintenance.adapter.out.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Circuit breaker sencillo para las llamadas de Mantenimiento hacia Disponibilidad
 * (docs/06-estandares/estandares-transversales.md): se abre al fallar el porcentaje acordado sobre una
 * ventana de llamadas y espera un tiempo antes de dejar pasar una única sonda en semiabierto.
 */
final class AvailabilityCircuitBreaker {

    enum State {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    private static final Logger LOG = LoggerFactory.getLogger(AvailabilityCircuitBreaker.class);

    private final boolean[] outcomes;
    private final int failureRateThreshold;
    private final Duration openDuration;
    private final Clock clock;

    private State state = State.CLOSED;
    private Instant openUntil;
    private boolean probeInFlight;
    private int index;
    private int count;
    private int failures;

    AvailabilityCircuitBreaker(int windowSize, int failureRateThreshold, Duration openDuration, Clock clock) {
        if (windowSize <= 0) {
            throw new IllegalArgumentException("windowSize must be positive");
        }
        if (failureRateThreshold <= 0 || failureRateThreshold > 100) {
            throw new IllegalArgumentException("failureRateThreshold must be between 1 and 100");
        }
        this.outcomes = new boolean[windowSize];
        this.failureRateThreshold = failureRateThreshold;
        this.openDuration = Objects.requireNonNull(openDuration, "openDuration");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Indica si la llamada puede ejecutarse según el estado actual del circuit breaker. */
    synchronized boolean tryAcquire() {
        if (state == State.CLOSED) {
            return true;
        }
        if (state == State.OPEN) {
            if (clock.instant().isBefore(openUntil)) {
                return false;
            }
            state = State.HALF_OPEN;
            probeInFlight = true;
            LOG.info("Availability circuit breaker moved to HALF_OPEN for a probe request");
            return true;
        }
        if (!probeInFlight) {
            probeInFlight = true;
            return true;
        }
        return false;
    }

    /** Registra una llamada completada (2xx o 404). Si estaba en semiabierto, vuelve a cerrado. */
    synchronized void recordSuccess() {
        if (state == State.HALF_OPEN) {
            resetWindow();
            state = State.CLOSED;
            probeInFlight = false;
            openUntil = null;
            LOG.info("Availability circuit breaker closed after successful probe");
            return;
        }
        if (state == State.CLOSED) {
            recordOutcome(false);
        }
    }

    /** Registra un fallo tras agotar reintentos o recibir una respuesta no recuperable. */
    synchronized void recordFailure() {
        if (state == State.HALF_OPEN) {
            open();
            LOG.warn("Availability circuit breaker reopened after failed probe until {}", openUntil);
            return;
        }
        if (state == State.CLOSED) {
            recordOutcome(true);
            if (count == outcomes.length && failures * 100 >= outcomes.length * failureRateThreshold) {
                open();
                LOG.warn("Availability circuit breaker opened ({}/{} failed) until {}", failures, outcomes.length,
                        openUntil);
            }
        }
    }

    synchronized State state() {
        return state;
    }

    private void recordOutcome(boolean failed) {
        if (count == outcomes.length && outcomes[index]) {
            failures--;
        }
        outcomes[index] = failed;
        if (failed) {
            failures++;
        }
        index = (index + 1) % outcomes.length;
        if (count < outcomes.length) {
            count++;
        }
    }

    private void open() {
        state = State.OPEN;
        openUntil = clock.instant().plus(openDuration);
        probeInFlight = false;
    }

    private void resetWindow() {
        for (int i = 0; i < outcomes.length; i++) {
            outcomes[i] = false;
        }
        index = 0;
        count = 0;
        failures = 0;
    }
}
