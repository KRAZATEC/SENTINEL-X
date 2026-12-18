package com.sentinelx;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FoundationTest {
  @Test
  void staleFailedAndUninitializedSamplesAreNotReady() {
    Probes probes = mock(Probes.class);
    var controller = new FoundationController(probes);
    when(probes.latest()).thenReturn(
        new FoundationStatus(Instant.now(), null, Map.of()),
        new FoundationStatus(Instant.EPOCH, null, Map.of("db", true)),
        new FoundationStatus(Instant.now(), null, Map.of("ai", false)),
        new FoundationStatus(Instant.now(), null, Map.of("db", true)));
    for (int code : new int[]{503, 503, 503, 200}) {
      assertEquals(code, controller.ready().getStatusCode().value());
      assertEquals("UP", controller.live().get("status"));
    }
  }
}
