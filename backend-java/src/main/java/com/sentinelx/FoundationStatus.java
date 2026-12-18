package com.sentinelx;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

record FoundationStatus(Instant observedAt, UUID correlationId, Map<String, Boolean> checks) {
  boolean ready() {
    return observedAt.isAfter(Instant.now().minusSeconds(30))
        && !checks.isEmpty() && checks.values().stream().allMatch(Boolean::booleanValue);
  }
}
