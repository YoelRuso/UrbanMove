package com.urbanmove.reservations.adapter.in.sqs;

import com.urbanmove.reservations.application.port.in.RideEventHandler;
import com.urbanmove.reservations.domain.ReservationId;
import com.urbanmove.reservations.domain.ResourceId;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** Traducción del mensaje, con el ejemplo del contrato de RideStarted. */
class RideEventListenerTest {

    private final RideEventHandler handler = mock(RideEventHandler.class);
    private final RideEventListener listener = new RideEventListener(handler, JsonMapper.builder().build());

    private static String example() throws IOException {
        return Files.readString(Path.of("../../contracts/events/examples/RideStarted.json"));
    }

    @Test
    void passesTheReservationAndResourceToTheApplication() throws IOException {
        listener.onMessage(example());

        verify(handler).rideStarted(UUID.fromString("7b0f6f0e-3f2e-4a58-9d4a-000000000005"),
                new ReservationId(UUID.fromString("3d9c1a52-8f0e-4b7a-9c64-2e5f7a8b9c10")),
                new ResourceId(UUID.fromString("f0e1d2c3-b4a5-4968-8776-5a4b3c2d1e0f")));
    }

    @Test
    void ignoresRidesWithoutReservationAndOtherEvents() throws IOException {
        listener.onMessage(example().replace("\"3d9c1a52-8f0e-4b7a-9c64-2e5f7a8b9c10\"", "null"));
        listener.onMessage(example().replace("\"RideStarted\"", "\"RideFinished\""));

        verifyNoInteractions(handler);
    }

    @Test
    void failsOnAnUnknownVersionSoTheMessageEndsInTheDlq() throws IOException {
        String message = example().replaceAll("\"schemaVersion\"\\s*:\\s*1", "\"schemaVersion\": 2");

        assertThatThrownBy(() -> listener.onMessage(message)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(handler);
    }
}
