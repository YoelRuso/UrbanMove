package com.urbanmove.rides.domain;

/** El viaje no admite el cambio de estado pedido, por ejemplo finalizar uno que ya terminó. */
public class InvalidTransitionException extends RuntimeException {

    public InvalidTransitionException(RideId id, RideStatus from, RideStatus to) {
        super("Ride " + id.value() + " cannot go from " + from + " to " + to);
    }
}
