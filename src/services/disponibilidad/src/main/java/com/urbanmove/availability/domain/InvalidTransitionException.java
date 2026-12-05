package com.urbanmove.availability.domain;

/** Un evento pide una transición que el ciclo de vida del recurso no permite desde su estado actual. */
public class InvalidTransitionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidTransitionException(ResourceId id, ResourceState from, String event) {
        super("Resource " + id.value() + " cannot apply " + event + " from state " + from);
    }
}
