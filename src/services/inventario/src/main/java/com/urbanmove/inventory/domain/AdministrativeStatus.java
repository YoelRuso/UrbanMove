package com.urbanmove.inventory.domain;

/**
 * Estado administrativo del activo. Es independiente del estado operativo, que es de Disponibilidad
 * (ADR 0005). En la versión 1 solo existe {@link #ACTIVE}: la baja ({@code RETIRED}) sigue por decidir
 * (docs/02-servicios/inventario-de-recursos.md).
 */
public enum AdministrativeStatus {
    ACTIVE
}
