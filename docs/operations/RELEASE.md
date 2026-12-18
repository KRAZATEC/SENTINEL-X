# Local release runbook

## Start and stop

Use Docker Desktop in Linux container mode and PowerShell 7. Keep Docker data on a disk with room for Python ML layers, the Maven cache and optional model weights. Build one image at a time on memory-constrained machines. The initial build needs network access. From the extracted root run the README commands. Setup creates random installation secrets once. Preserve the ignored .env with its matching volumes. Never paste expanded Compose configuration into tickets.

The default project is sentinel-foundation. The browser uses http://127.0.0.1:5173 and the API listens on loopback port 8080. The AI service and Kafka workers stay internal. Register the first account, create an organization and create a project. There are no seeded credentials. Stop using docker compose stop. Avoid deleting volumes. Back up PostgreSQL and object data before an upgrade and test recovery on a separate installation. Flyway migrates on API startup. Restore the previous application images and a matching pre-upgrade backup if schema compatibility changes.

## Local inference

    docker compose --profile local-llm up -d ollama
    docker compose exec -T ollama ollama pull smollm2:135m
    ./scripts/verify-offline.ps1

The last command requires the built AI image and preloaded weights. It launches disposable containers on an internal network using read-only weights. This checks generation and routing, not answer quality or a fully air-gapped platform installation. Set OLLAMA_MODEL to the installed model name, recreate ai and enable local summaries in organization policy if needed. The small model is suitable for a connectivity test. Keep monitoring enabled independently of model availability.

Cloud access is off. The Compose key names are SENTINEL_OPENAI_API_KEY and SENTINEL_GROQ_API_KEY. They do not inherit the workstation's generic provider keys. Leave these unset. Hybrid and cloud behavior is covered by mock contracts only. See [monitoring](../api/MONITORING.md) for routing controls.

## Observability

    $env:OTEL_EXPORTER_OTLP_ENDPOINT='http://otel:4318'
    docker compose --profile observability up -d otel prometheus grafana ai
    docker compose logs --tail 30 otel
    docker compose logs --tail 30 api monitor cortex

Open Grafana at http://127.0.0.1:3000 as admin with the generated GRAFANA_PASSWORD. For older installations add a fresh random password and DISABLE_GRAFANA_ADMIN=false before first launch. Prometheus scrapes /actuator/prometheus. Check the target and the rules for API downtime and HTTP 5xx rate. FastAPI emits OTLP spans when configured. The collector prints diagnostic output. There is no durable trace store or cross-service trace guarantee. Alert rules do not send notifications by themselves.

## Failure handling

Inspect docker compose ps and health endpoints first. Check the API logs for migration or dependency failures and the worker logs for processing failures. A recent poll heartbeat can coexist with a failed job. Inspect monitoring_outbox for attempts, next_attempt and failed_at. Inspect consumer dead-letter topics and correlate references with the source job before replay. Preserve the original identifiers. Never replay external effects blindly. Resolve permissions and dependency failures before initiating a replacement investigation.

## Production boundary

This release targets a single trusted host. Keep the API, workers, data services and metrics off public networks. For production require TLS termination and secure cookies (COOKIE_SECURE=true), controlled enrollment, restricted service identities, managed secrets, broker ACLs and encryption, protected metrics and internal traffic, audited backups and retention, rate and load limits, resource budgets and external alert delivery. Validate restore, failover, latency, tenant isolation and incident runbooks in staging. The Compose profile alone does not establish these controls.

## Recheck the optional services

Run ./scripts/verify-observability.ps1 from the root with the generated Grafana administrator credential. It validates the rules, checks an active API scrape, queries dashboard sx-ops and looks for recent spans. Set OTEL_EXPORTER_OTLP_ENDPOINT=http://otel:4318 in .env for persistent trace export across container recreation when using this profile. On a constrained machine, stop unused optional services and clear that variable before recreating ai. The observability script can recreate ai, so run it during a maintenance window.

    docker compose --profile observability stop grafana prometheus otel
    docker compose --profile local-llm stop ollama
    docker compose stop

These commands preserve volumes. To restart all optional services set the OTLP endpoint and use docker compose --profile observability --profile local-llm up -d --no-build --wait --wait-timeout 720. The local model connection remains optional. Running setup again would change credentials, so it refuses to overwrite an existing .env.
