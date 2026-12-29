package com.urbanmove.maintenance.domain;

/** Por qué se abrió la orden. {@code MANUAL} es la que abre una persona. */
public enum MaintenanceReason {
    LOW_BATTERY,
    BREAKDOWN,
    EXCESSIVE_USE,
    MANUAL
}
