package com.urbanmove.maintenance.domain;

/** Estados de la orden. Activa es {@code OPEN} (el recurso sigue en la calle) o {@code IN_PROGRESS} (retirado). */
public enum MaintenanceStatus {
    OPEN,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}
