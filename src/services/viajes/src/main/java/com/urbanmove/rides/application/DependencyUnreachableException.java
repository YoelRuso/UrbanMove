package com.urbanmove.rides.application;

import java.util.Objects;

/**
 * Un servicio del que depende Viajes no responde (timeout, error de red o 5xx). Viajes falla cerrado: no
 * inicia ni termina el viaje y el usuario reintenta (503, docs/02-servicios/viajes.md).
 */
public class DependencyUnreachableException extends RuntimeException {

    /** Servicio que no responde. Da el código de error, por ejemplo {@code ZONES_UNREACHABLE}. */
    public enum Dependency {
        RESERVATIONS,
        AVAILABILITY,
        ZONES
    }

    private final Dependency dependency;

    public DependencyUnreachableException(Dependency dependency, String message) {
        super(message);
        this.dependency = Objects.requireNonNull(dependency, "dependency");
    }

    public DependencyUnreachableException(Dependency dependency, String message, Throwable cause) {
        super(message, cause);
        this.dependency = Objects.requireNonNull(dependency, "dependency");
    }

    public Dependency dependency() {
        return dependency;
    }

    public String code() {
        return dependency.name() + "_UNREACHABLE";
    }
}
