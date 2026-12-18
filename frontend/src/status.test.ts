import { test, expect } from "vitest";
import { state } from "./status";
test("never marks missing, stale or failed probes healthy", () => {
  const sample = {
    observedAt: new Date(1000).toISOString(),
    checks: { Kafka: true },
    correlationId: null,
  };
  expect(state(null, false)).toBe("Checking services");
  expect(state(sample, false, 1000)).toBe("Operational");
  expect(state(sample, false, 32000)).toBe("Stale results");
  expect(state(sample, true, 1000)).toBe("Connection lost");
  sample.checks.Kafka = false;
  expect(state(sample, false, 1000)).toBe("Degraded");
});
