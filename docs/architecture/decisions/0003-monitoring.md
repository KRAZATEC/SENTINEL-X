# 0003 | Local monitoring windows

One version-scoped SDK batch closes one window. This avoids guessing event-time boundaries or joining unrelated event streams. The SDK omits tenant and model IDs on the wire. Java derives scope from the credential and schema before persisting. Retries use a batch UUID and stable event IDs.

Java owns PostgreSQL, incident policy and evidence. A transactional outbox sends references through Kafka. A Python consumer fetches bounded snapshots via an authenticated Java endpoint. It computes metrics and detectors with no inference dependency. Java atomically stores revisions and queues result events. This uses HTTP for the worker result handoff, with Kafka distribution after acceptance. Separate Java consumption of independent Python result topics is still on the Phase 4 roadmap.

Use local bounded JSONB samples and reports until MinIO authorization, retention and lifecycle management are implemented. Operators must limit test data volume. A monitoring worker shares a build image with the API but has no provider credentials. Project roles continue to govern read access. Local credentials and plaintext internal Docker networking require hardening before deployment.
