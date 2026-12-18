export type Sample = {
  observedAt: string;
  correlationId: string | null;
  checks: Record<string, boolean>;
};
export function state(s: Sample | null, failed: boolean, now = Date.now()) {
  if (failed) return "Connection lost";
  if (!s || !Object.keys(s.checks).length) return "Checking services";
  if (!(Date.parse(s.observedAt) > now - 30000)) return "Stale results";
  return Object.values(s.checks).every(Boolean) ? "Operational" : "Degraded";
}
