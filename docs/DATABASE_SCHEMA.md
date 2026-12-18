## Release update for phases 4 through 9

V4 adds investigations, investigation_steps, documents with 256-dimensional vectors, threat_indicators, security_events, response_actions, approvals, response_effects and organization_policies. The outbox references exactly one window or investigation. Review backend-java/src/main/resources/db/migration for authoritative constraints.

# Storage and event design | proposed

Phase 3 adds version-scoped telemetry, Flyway V3, Kafka reference delivery, a Python worker, health history, drift evidence and the private inference gateway. See [monitoring operations](api/MONITORING.md) and [ADR 0003](architecture/decisions/0003-monitoring.md) for current contracts and limits. Earlier phase notes below are historical.


Flyway versions 1 and 2 live under backend-java/src/main/resources/db/migration. Schema sentinel_core owns users, refresh_sessions, refresh_tokens, organizations, roles, permissions, role_permissions, organization_members, projects, project_members, audit_logs, command_receipts, monitored_models, model_versions, incidents and incident_evidence. Public retains vector and the foundation probe table. Identity is global and grants are organization-specific. No model weights are stored. See [tenant access](architecture/decisions/0002-tenant-access.md).


The local PostgreSQL initialization enables vector. Domain topics remain planned. The Kafka verification topic is temporary.


Blueprint §§7–12, 16. No schema or topic has been deployed.

## PostgreSQL write ownership

Java owns the following blueprint records except the derived vector index. Spring Data JPA / Hibernate transactions and Flyway migrations manage authoritative state. Use separate service roles and schemas. Python receives authorized inputs and publishes computed results. Java validates and persists the user-facing projections.

| Group | Tables and relationships |
|---|---|
| Identity | organizations and users join through organization_members and roles. role_permissions links roles to permissions |
| Registry | organizations → projects → monitored_models → model_versions → model_baselines. Keep input schema and artifact version immutable |
| Measurements | prediction_events references version and payload. model_metrics and drift_results reference model version, detector/configuration and window |
| Detection | detector_definitions → anomaly_events. security_events links to threat_indicators with provenance and expiration |
| Cases | incidents → incident_evidence and investigations → investigation_steps. Store source IDs, timestamps, report references and status revisions |
| Control | response_actions → approvals. audit_logs records actors, decisions and outcomes. notifications tracks delivery. provider_configs contains non-secret metadata |
| Knowledge | Java owns documents and permissions. Python owns derived document_chunks with pgvector embeddings, source revision and access metadata |

Proposed additions cover scoped project grants and API key hashes, refresh sessions, policy versions, integrations, delayed labels, deployment records, evidence manifests, indicator links, incident history, action attempts, document grants, outbox and consumer receipts. Python needs its own durable job checkpoints, window state, result outbox and deduplication records. Do not allow writes to Java business tables. Refuse retrieval on stale or unverifiable grants.

Use UUIDs, UTC event and ingestion timestamps, organization IDs on tenant records, project scope where applicable and composite constraints to reject cross-tenant references. Index scope plus time, model, status and entity. Enforce scoped event uniqueness, version uniqueness and command idempotency. Serialize concurrent incident correlation with a unique active correlation key. Record every contributing result once. Append-only audit permissions. Consider row-level security only with tested connection-pool context isolation.

MinIO stores baselines, payloads, evidence, reports and artifacts behind scoped access. Stage immutable objects, check digest before committing references and sweep unreferenced uploads after a grace period. Retain referenced evidence under policy. Plan deletion across SQL, objects, vectors and caches. Partition only after measuring volume. Redis holds expiring cache entries, rate limits and coordination. Never lose approvals or evidence on a Redis flush.

## Kafka routes

| Topic | Publisher → subscriber and effect |
|---|---|
| telemetry.predictions.v1 | SDK through Java ingestion → Python monitoring |
| telemetry.metrics.v1 | Authorized collector through Java → monitoring |
| security.events.v1 | Approved collector through Java → detection |
| detection.completed.v1 | Python → Java detection history and non-drift correlation |
| model.drift.detected.v1 | Python → Java drift correlation. Same result ID as any corresponding completion |
| incident.created.v1 | Java → notification and Cortex intake for context only |
| investigation.requested.v1 | Java → Python. Only authorized start signal |
| investigation.completed.v1 | Python → Java report validation and persistence |
| response.requested.v1 | Java → Java response worker with fresh authorization check |
| response.completed.v1 | Response worker → Java lifecycle and audit |
| notification.requested.v1 | Java → delivery worker |
| monitoring.evaluated.v1 (proposed) | Python → Java historical metrics and drift windows including healthy outcomes |

Envelope fields are event_id, event_type, event_version, occurred_at, organization_id, project_id, correlation_id, source and data. Propagate trace context in headers. Version JSON Schemas in docs/events. Key by tenant, project and model version or aggregate ID. No ordering assumption across topics. Include minimal approved fields or object references. Authenticate producers, restrict topic access and validate scope against stored entities.

Use at-least-once transport. Write state and outbox together. Relay may publish twice. Commit consumer receipt and durable result or job together before acknowledging. Deduplicate by consumer and event ID, then by domain result ID for equivalent events. Use deterministic window keys and revision checks for delayed data. Reject stale completion transitions after cancellation. Apply bounded exponential backoff with jitter, circuit breakers, queue caps, dead-letter topics per source, redacted diagnostics and audited replay. Test crashes before publish and after commit, duplicate results, reordered messages, poison records and unavailable storage.
