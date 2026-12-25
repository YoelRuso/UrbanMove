package com.urbanmove.availability.application.port.in;

import com.urbanmove.availability.domain.ResourceId;
import com.urbanmove.availability.domain.ResourceType;
import com.urbanmove.availability.domain.ZoneId;

import java.util.Objects;
import java.util.UUID;

/**
 * Eventos del catálogo que cambian el estado operativo, ya traducidos por el adaptador de entrada. Solo
 * llevan lo que Disponibilidad necesita; {@code eventId} es la clave de idempotencia (ADR 0002).
 */
public sealed interface ResourceEvent {

    UUID eventId();

    ResourceId resourceId();

    /** Nombre del evento en el catálogo, por ejemplo {@code VehicleReserved}. */
    default String eventType() {
        return getClass().getSimpleName();
    }

    record VehiclePurchased(UUID eventId, ResourceId resourceId, ResourceType type, ZoneId initialZone)
            implements ResourceEvent {
        public VehiclePurchased {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(resourceId, "resourceId");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(initialZone, "initialZone");
        }
    }

    record VehicleReserved(UUID eventId, ResourceId resourceId) implements ResourceEvent {
        public VehicleReserved {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(resourceId, "resourceId");
        }
    }

    record ReservationCancelled(UUID eventId, ResourceId resourceId) implements ResourceEvent {
        public ReservationCancelled {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(resourceId, "resourceId");
        }
    }

    record ReservationExpired(UUID eventId, ResourceId resourceId) implements ResourceEvent {
        public ReservationExpired {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(resourceId, "resourceId");
        }
    }

    record RideStarted(UUID eventId, ResourceId resourceId) implements ResourceEvent {
        public RideStarted {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(resourceId, "resourceId");
        }
    }

    record RideFinished(UUID eventId, ResourceId resourceId, ZoneId destination) implements ResourceEvent {
        public RideFinished {
            Objects.requireNonNull(eventId, "eventId");
            Objects.requireNonNull(resourceId, "resourceId");
            Objects.requireNonNull(destination, "destination");
        }
    }
}
