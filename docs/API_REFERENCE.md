## Release update for phases 4 through 9

Use [enterprise](api/ENTERPRISE.md), [monitoring](api/MONITORING.md) and [investigations and approvals](api/OPERATIONS.md) together. Generated schemas are available from the API at /v3/api-docs.

# Interface inventory | target catalogue

Phase 3 adds version-scoped telemetry, Flyway V3, Kafka reference delivery, a Python worker, health history, drift evidence and the private inference gateway. See [monitoring operations](api/MONITORING.md) and [ADR 0003](architecture/decisions/0003-monitoring.md) for current contracts and limits. Earlier phase notes below are historical.


For implemented sessions, users, organizations, projects, model versions, manual incidents and audit endpoints, see the [enterprise API guide](api/ENTERPRISE.md). Monitoring, detection, investigation, AI policy and response operations remain planned.


Implemented foundation routes are GET /health/live, GET /health/ready on both services and Java GET /api/v1/system/status. Java readiness returns 503 for missing, failed or stale probes. The status route returns the last snapshot with observedAt, correlationId and checks. Internal GET /internal/probe requires an X-Correlation-Id UUID and Bearer service token. See the Phase 2 guide for delivered domain routes. Four JSON Schemas and the provider contract are in docs/api and docs/events.


Blueprint §§6–10, 12, 14–16. See foundation scope above. Paths below expand under Java /api/v1 unless labeled internal. Preserve §9.3 as the mandatory catalogue. Generate OpenAPI and validate examples against schemas during implementation.

| Domain | Methods and paths |
|---|---|
| Sessions | POST /auth/register, /auth/login, /auth/refresh, /auth/logout |
| Users | GET /users/me, /users. PATCH /users/{userId} |
| Tenancy | POST and GET /organizations, /projects. GET /organizations/{id}, /projects/{id}. PATCH /projects/{id} |
| Registry | POST and GET /models, /models/{id}/versions. GET and PATCH /models/{id}. GET /models/{id}/health, /models/{id}/metrics, /models/{id}/drift |
| Ingestion | POST /telemetry/predictions, /telemetry/metrics, /telemetry/events. GET /telemetry/events, /telemetry/metrics |
| Detectors | POST /detections/run. GET /detections, /detections/{id}, /detections/{id}/explanation |
| Incidents | POST and GET /incidents. GET and PATCH /incidents/{id}. GET /incidents/{id}/evidence. POST /incidents/{id}/investigations |
| Investigations | GET /investigations/{id} and its /steps and /report. POST /investigations/{id}/cancel |
| Providers | GET and POST /ai/providers. PATCH /ai/providers/{id}. GET /ai/models, /ai/health. PUT /ai/policy. POST /ai/providers/{id}/health-check |
| Response | GET and POST /response/actions. GET /response/actions/{id}, /approvals, /audit-logs. POST /response/actions/{id}/approve, /reject or /execute under the same action ID |

Additional contracts needed for project grants and keys, baselines, labels, indicator and deployment queries, documents and permissions, integrations and connection tests, investigation progress and cancellation propagation, dry runs, runtime status and SSE. Approve these before dependent screens. Prefer scoped bearer-authenticated streaming with reconnect and authoritative refetch. Never place tokens in URLs.

## Internal Python

GET /health/live and /health/ready on both backends with minimal status. FastAPI GET /v1/investigations/{id}, /v1/providers. POST /v1/monitoring/evaluate, /v1/drift/evaluate, /v1/anomalies/score, /v1/explanations/generate, /v1/investigations, /v1/providers/health-check. Authenticate service calls with short-lived audience-specific credentials and delegated scope. The investigation API and event consumer share a job ID and deduplication boundary. Use Kafka for normal starts. Never let a direct call evade Java policy.

## Contract rules

- Spring Security with hashed local credentials, short-lived access JWTs, rotated revocable refresh sessions, login limits and lockout. Keep OIDC extensible and MFA as future hardening. Enforce object access, tenant membership and project grants for every operation. Apply CORS allowlist, secure headers and CSRF defenses for cookie flows.
- Bean Validation and Pydantic validate bounded types and sizes. Use parameterized queries. Return stable error code, safe message, field errors, request and correlation IDs. Paginate with stable sort and tie-break ID. Scope idempotency keys by operation and actor, reject changed payload on reuse. Acknowledge asynchronous acceptance only after durable commit.
- Prediction envelope includes event, organization, project, model, version, event timestamp, request ID, features, prediction value and optional probabilities, latency, status and optional ground truth. Verify scope from project key. SDK resolves model name and version to canonical identity. Normalize label to value and preserve scalar confidence separately without manufacturing a probability distribution.
- Python SDK supports validation, redaction, batching, timeouts, bounded backoff, optional bounded local buffering and correlation IDs. Never accept an admin credential as the SDK project key. Preserve event IDs on replay.
- Integration adapters need explicit capabilities, configuration validation, scoped secrets, real connection tests, timeouts and visible unavailable states. Track OpenTelemetry collectors, FastAPI/Flask middleware, scikit-learn/PyTorch wrappers, serving endpoints, GitHub issues, Slack/email and Prometheus ingestion. Blueprint §14 labels these future integrations. Plan them in Phase 7 with individually recorded verification. Label development adapters and document real setup separately.
- Contract files planned for docs/api/error.schema.json, docs/api/prediction.schema.json, docs/api/incident.schema.json, docs/api/provider.md and docs/events/envelope.schema.json. Include accepted and rejected examples and cross-language compatibility tests. See [event routes](DATABASE_SCHEMA.md).
