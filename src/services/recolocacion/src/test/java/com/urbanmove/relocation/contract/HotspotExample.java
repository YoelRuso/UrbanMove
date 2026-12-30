package com.urbanmove.relocation.contract;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;

public final class HotspotExample {

    private HotspotExample() {
    }

    public static String message() {
        try {
            return Files.readString(Contracts.ROOT.resolve("events/examples/DemandHotspotDetected.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
