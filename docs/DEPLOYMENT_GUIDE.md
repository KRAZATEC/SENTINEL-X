## Release update for phases 4 through 9

Use the [current release runbook](operations/RELEASE.md) for installation, optional services and recovery. For staging with an existing host HTTPS proxy use docker compose -f docker-compose.yml -f compose.hardened.yml config --quiet before up. The override removes direct Java host access and sets secure cookies. Do not use it for plain HTTP or integration tests.

# Deployment plan | local foundation

Phase 3 adds version-scoped telemetry, Flyway V3, Kafka reference delivery, a Python worker, health history, drift evidence and the private inference gateway. See [monitoring operations](api/MONITORING.md) and [ADR 0003](architecture/decisions/0003-monitoring.md) for current contracts and limits. Earlier phase notes below are historical.


Phase 2 requires JWT_SECRET as 64 hexadecimal characters, distinct from SERVICE_TOKEN. Use HTTPS and COOKIE_SECURE=true outside loopback. Back up the database before deploying migrations. Flyway maintains sentinel_core. Consult [enterprise operations](api/ENTERPRISE.md).


The local Compose project is sentinel-foundation. Use the commands in DEVELOPMENT_GUIDE.md. Public mappings are loopback only. Optional profiles are local-llm and observability. Grafana requires setting DISABLE_GRAFANA_ADMIN=false with a strong GRAFANA_PASSWORD before first use. Prometheus scrapes the Java actuator. Distributed tracing remains pending. Never deploy these development credentials or the single plaintext Kafka node to production. MinIO uses a locally verified image digest. A fresh machine needs access to that image or an approved compatible image supporting curl and mc.


Local Docker Compose is the primary target. See [week 1](DEVELOPMENT_GUIDE.md) for proposed verification. Pin and test versions before publishing installation instructions.

| Configuration | Purpose |
|---|---|
| dev | Frontend, Java, FastAPI and workers, PostgreSQL with pgvector, Redis, Kafka and MinIO. Optional Ollama and observability profiles |
| test | Disposable stores, deterministic fixtures, contract and integration suites |
| offline | Preloaded local inference and embeddings, local services, outbound traffic blocked |
| cloud | Separate containers in one environment with managed equivalents where selected. Approved cloud inference |
| hybrid | Reachable approved local runtime and explicit cloud eligibility. Local-first default |

Bind local public ports to loopback. Keep databases, Kafka, object storage and AI APIs private with service authentication. Use TLS, distinct credentials, least privilege, secret injection, controlled migrations, tested backups and restore, graceful shutdown, readiness gates and rollback procedures for deployment. Never require GPU hosting in a generic cloud container. Verify external services with authorized endpoints before claiming deployment.

Before disconnecting, cache images, packages, migrations, weights, tokenizers, embeddings, frontend assets and intelligence snapshots. Verify local DNS, disable external integrations and cloud probes, block outbound access and restart. Test monitoring and local investigation, then remove the LLM and verify detection and incident continuity. Show stale snapshots, queued outbound jobs and unavailable capabilities.

Instrument browser, Java, Kafka propagation and Python with OpenTelemetry. Export through a collector, propose Tempo for trace retrieval, Prometheus for metrics and Grafana for dashboards. Use correlated redacted structured logs. Track API rates, latency and errors, ingestion, lag, queue depth, detector duration, scoring throughput, provider health, tokens and latency, tool results, investigation duration, action failures and DB pool use. Alert on outages, lag, saturation, provider failures and unusual errors. Exclude secrets, sensitive payloads and prompts from logs and labels. Validate a trace across ingestion and detection before release.
