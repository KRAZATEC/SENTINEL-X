# Phase 3 | Monitoring and inference

The local monitoring flow requires Java, PostgreSQL, Kafka and the Python monitor. It works with no provider credentials. The separately hosted FastAPI process exposes internal analytics and inference. The monitor runs the same Python library in its own process.

## Local demonstration

From the root in PowerShell 7, with Docker Desktop, uv and a registered local account, optionally run

    uv run --project ai-engine --frozen python scripts/demo-monitoring.py

This prompts for local credentials in the terminal and creates a permanent, clearly labelled synthetic organization, project, model, baseline, two windows and one drift incident. Each invocation creates a new lab. It revokes its temporary ingestion key after submission. Sign in or reload the console at http://127.0.0.1:5173. Select the new organization and choose Open project, then Monitoring. Select either bar to compare the two batches. Expect 60 stable observations followed by 60 shifted observations, with no labelled accuracy. The incident references the exact stored report. The script uses the default API port 8080.

## API and SDK

Use the bearer, write header and organization header from [enterprise operations](ENTERPRISE.md) for management requests. The version in a route is the UUID returned by the registry, distinct from a display version such as v1. Use the Java base prefix /api/v1.

1. Register a model and a version in a project. Choose up to 128 input fields from NUMBER, STRING and BOOLEAN. All declared fields must be present. A null value represents missing data. Use pseudonymous data only.
2. POST /versions/{version}/baselines as an administrator or ML engineer. Supply task (classification or regression) and samples (30–1000 feature objects). The newest committed baseline at submission applies. Every window pins the baseline ID. Baselines are immutable. Supply a UUID Idempotency-Key for retries.
3. POST /versions/{version}/keys as the organization administrator. Save the returned api_key in a local secret store and retain the key id for revocation. Only its digest is persisted. DELETE /versions/{version}/keys/{id} disables subsequent ingestion.
4. POST /telemetry/predictions takes X-Project-Key and X-Sentinel-Request set to 1. No user token. Body fields are batch_id (UUID) and events (1–512 rows). The key binds exactly one organization, project, model and version. These scope fields come from the registry and are omitted from the SDK body. The full canonical prediction schema in prediction.schema.json describes the enriched event, not this transport batch. Use one batch for one observation window. A one-event request is valid but cannot establish drift. A retry with the same batch UUID and serialized events returns the same window_id with duplicate true. Changed content returns 409. Reusing an event ID in another batch for the same version is rejected. The 202 response confirms persistence, not completion.
5. Each event contains event_id, event_timestamp with timezone, request_id, features, status (SUCCESS or ERROR), latency_ms and prediction with value and optional probabilities or scalar confidence. Optional ground_truth and label_source support labelled evaluation. The SDK limits the complete wire body to 750000 bytes. Keep each baseline and batch below that size. The server bounds serialized sample and event arrays separately. Explicitly redact private fields before upload. The SDK can null selected features.
6. PUT /versions/{version}/labels/{event} with value and source adds a delayed label or corrects one after evaluation. Wait for each revision before sending the next update. A pending result returns 409. Re-evaluation retains previous reports. A changed label never creates another incident for the same window.
7. GET /models/{model}/health, /metrics or /drift under the same model returns newest-first windows. Optional versionId, page and size filter history. GET /monitoring/{window}/{revision} resolves an incident evidence reference. Results are organization- and project-scoped. An empty history is a valid response.

Install the SDK in your own project using uv add --editable ./sdk/python. The version-scoped key replaces the need to repeat a model name on each request.

```python
import os
from sentinelx import SentinelClient

with SentinelClient("http://127.0.0.1:8080", os.environ["SENTINEL_PROJECT_KEY"],
                    buffer_size=60, retries=2, timeout=30) as client:
    for i in range(60):
        client.log_prediction(features={"amount": i, "segment": "A"},
                              prediction={"label": "ok", "probability": 0.85},
                              latency_ms=10 + i / 3)
```

The optional bounded buffer is in memory. Normal context exit flushes pending records. For application-level retries across restarts preserve the original event IDs and batch_id and use client.send(events, batch_id=...). Use HTTPS outside loopback.

## Interpretation

- State describes feature drift only. HEALTHY does not certify model quality or service availability. PENDING means accepted. INSUFFICIENT_DATA includes features below 30 non-null observations. INVALID denotes worker validation failure. Ordinary malformed inputs are rejected earlier by Java.
- Numeric tests use a two-sample KS statistic of at least 0.25 and a p-value below 0.01 divided by the number of features. Interpret ties and repeated observations cautiously. Wasserstein distance is in feature units. PSI and base-2 Jensen–Shannon use smoothed bins derived from reference quantiles. Categorical drift triggers at 0.10 bits. A missing-rate difference of at least 15 percentage points also triggers when sample counts suffice. These are initial fixed policy values. Input drift alone does not establish concept drift.
- Report p50, p95 and p99 latency, throughput estimated from the event time span, error rate and label coverage. Quality uses successful labelled predictions only. Classification includes accuracy, macro precision/recall/F1, a confusion matrix up to 50 classes and calibration when probability distributions exist. Brier scores sum contributions across classes. ECE uses ten confidence buckets. Regression reports MAE and RMSE. Do not interpret one labelled event as representative.
- Isolation Forest uses 64 trees, seed 42, numeric features with at least 30 observations, reference median imputation and contamination 0.05. Higher negative score_samples values indicate stronger anomaly scores. Examples show the largest scaled median deviation for context. They are not causal or SHAP contributions. These flags alone do not open incidents. The Java service opens one MEDIUM incident per drifted window. There is no cross-window incident correlation yet.

## Messaging and storage

Flyway V3 adds relational baselines, version-scoped key digests, individual prediction events, windows, immutable result revisions and a transactional outbox. Local bounded JSON payloads stay in PostgreSQL. Larger object-backed datasets and automated retention remain pending. The outbox sends telemetry.predictions.v1 references to Kafka. The worker fetches the authorized window and posts the result using X-Service-Token and X-Sentinel-Request over the internal network. Java locks the window, rejects stale work, commits the report and evidence, then publishes monitoring.evaluated.v1 and, when applicable, model.drift.detected.v1. Kafka carries identifiers rather than raw features. A crash may cause redelivery. Consumers retry bounded failures and publish dead-letter metadata. Recovery requires operator review. The monitor heartbeat checks recent polling and partition assignment, not evaluation success. Check worker logs and pending windows for processing failures.

## Private FastAPI endpoints

All /v1 routes require the internal Bearer credential. The service port is private. POST /v1/monitoring/evaluate, /v1/drift/evaluate, /v1/anomalies/score and /v1/explanations/generate accept baseline, task and events. GET /v1/providers lists configured model metadata. POST /v1/providers/health-check checks eligible model inventories. POST /v1/inference takes prompt, classification (restricted by default), allow_cloud (false), max_tokens and json_output. Responses include status, route attempts, provider, model, reported usage and latency on success. An unavailable route returns DEGRADED. Responses are never authorized action instructions.

Configure only needed variables in the ignored .env and recreate ai. AI_MODE defaults to local. Prefixes OLLAMA, LLAMACPP, GROQ and OPENAI use _MODEL, _URL, _API_KEY and _JSON (explicit capability flag). Ollama uses its server root. Other endpoints use an OpenAI-compatible API base including /v1. For local Ollama enable the local-llm Compose profile and provision weights before going offline. A host llama.cpp endpoint can use http://host.docker.internal:8080/v1 with an appropriate free port. Cloud endpoints require HTTPS and a configured key. AI_ALLOW_CLOUD=true is required in cloud and hybrid, as are allow_cloud=true and classification public on the request. AI_CLOUD_FIRST=true selects cloud priority. AI_CLOUD_FALLBACK=true explicitly permits fallback to cloud in hybrid mode. Local mode ignores cloud eligibility. Only use approved public text. Pattern-based redaction is limited and the caller is trusted to classify data. Compose uses SENTINEL_OPENAI_API_KEY and SENTINEL_GROQ_API_KEY for cloud secrets. Organization policy can enable local summaries. Persistent cost accounting is not implemented. No live provider is enabled by default.

## Checks

    docker compose build api
    docker compose build ai
    docker compose build web
    docker compose up -d --no-build --wait
    ./scripts/verify-enterprise.ps1
    $env:PYTHONPATH=(Resolve-Path sdk/python).Path
    uv run --project ai-engine --frozen pytest -q ai-engine/tests tests/contracts sdk/python/tests
    uv run --project ai-engine --frozen python ai-engine/scripts/evaluate_detectors.py

The isolated suite uses its own test topic, database, API and monitor. Broker topic records may remain until Kafka retention. The seeded benchmark fits scaling only on training rows. Its clean and shifted populations are synthetic. See [measured results](../research/detectors.json). Throughput here measures in-process scoring only.
