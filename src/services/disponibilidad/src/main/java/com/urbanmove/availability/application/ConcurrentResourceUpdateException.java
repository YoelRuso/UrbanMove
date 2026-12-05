package com.urbanmove.availability.application;

import com.urbanmove.availability.domain.ResourceId;

/** Otro evento cambió el mismo recurso a la vez. Se deshace la transacción y el mensaje se reintenta. */
public class ConcurrentResourceUpdateException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ConcurrentResourceUpdateException(ResourceId id) {
        super("Resource " + id.value() + " was changed concurrently");
    }
}
