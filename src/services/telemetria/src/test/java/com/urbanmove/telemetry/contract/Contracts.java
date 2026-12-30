package com.urbanmove.telemetry.contract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Lee los ejemplos de eventos de {@code src/contracts}, relativa a la carpeta del servicio. */
public final class Contracts {

    private Contracts() {
    }

    /** El ejemplo de {@code src/contracts/events/examples/<eventType>.json}. */
    public static String eventExample(String eventType) {
        Path file = Path.of("../../contracts/events/examples/" + eventType + ".json");
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer " + file.toAbsolutePath(), e);
        }
    }
}
