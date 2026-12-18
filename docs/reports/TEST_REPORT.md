# SENTINEL X verification report

**Local release candidate · 18 December 2026**  
Environment recorded during verification included Windows, PowerShell, Docker Desktop Linux containers, PostgreSQL 17 with pgvector, Java 21 and Python 3.12. Tests used synthetic inputs and disposable accounts. No paid provider call or outbound notification was made.

| Check | Observed result | Scope |
| --- | --- | --- |
| Java image | Passed | Maven verification ran 2 tests with no failures or skips. |
| Console image | Passed | One Vitest test, TypeScript and Vite production build. Main JavaScript bundle 226.25 kB before gzip. |
| AI, SDK and contract suites | 18 passed in 60.36 s | Monitoring, explanations, graph, retries, provider policies, SDK and mocked connections. One upstream Starlette/AnyIO deprecation warning. |
| Database, Java HTTP and workers | 5 passed in 121.35 s | Fresh test database, Flyway through V4, real Kafka, Redis, Java, AI, monitor and Cortex. Generated OpenAPI checked separately. |
| Local LLM | Passed on internal Docker network | Ollama 0.11.10 with SmolLM2-135M-Instruct Q4_K_M. One attempt, 16 prompt tokens and 12 completion tokens in 76,896 ms. Model quality was not scored. |
| Hosted inference and hybrid fallback | Contract tests only | Cloud disabled by request. No live OpenAI or Groq credential validation. |
| Outbound adapters | Test transports | No Slack post or GitHub issue was created. |
| Deployment | See the runtime section below | The hardened override passed Compose configuration validation. HTTPS termination was not deployed. |

## Tested behavior

- Registration, login, session rotation, replay, logout, lockout, malformed input, request headers, tenant isolation, updated membership and project permissions.
- Registry, incident transitions, scoped SDK keys, duplicate submissions, stable and shifted windows, delayed outcomes, evidence persistence and revoked-key rejection.
- Expired and current indicator matches, embeddings, four investigation steps, evidence citation and personal-document exclusion. An attempt to cancel a completed job was rejected.
- Proposal dry run, denied self-approval, premature execution, organization stop switch, rejection, approved rollback simulation and duplicate execution producing one verification audit record.

## Findings

The initial V4 migration failed because composite foreign keys lacked the referenced column lists. The corrected migration passed from a fresh database. During concurrent builds, a document request failed with a Java REST client error. A direct embedding check subsequently returned HTTP 200 with 256 components. The full isolated suite passed on a sequential rerun. The underlying cause of the first REST failure was not conclusively isolated. Do not infer a load guarantee.

The local test used a separate gateway process with a 120-second HTTP timeout. Two initial FastAPI requests returned DEGRADED. The Ollama log showed a canceled request at 12 seconds. Local-only inference now has a 120-second HTTP timeout and a 130-second overall limit. Cloud and hybrid budgets remain unchanged. Optional Cortex commentary still has a shorter 30-second client timeout. Cortex can still return evidence without a generated summary. The Ollama registry failed DNS resolution during preparation, so the local test used the [public GGUF](https://huggingface.co/bartowski/SmolLM2-135M-Instruct-GGUF) verified against SHA-256 2e8040ceae7815abe0dcb3540b9995eaa1fa0d2ca9e797d0a635ae4433c68c2d. The short name smollm2:135m is a local alias. A registry pull may select different weights.

## Reproduce

Build as in [the README](../../README.md). Run each check separately to reduce contention. Install uv for Python tests.

    $env:PYTHONPATH=(Resolve-Path sdk/python).Path
    uv run --project ai-engine --frozen pytest -q ai-engine/tests tests/contracts sdk/python/tests
    ./scripts/verify-enterprise.ps1
    ./scripts/verify-foundation.ps1 -ApplicationsOnly
    $env:PYTHONPATH=(Resolve-Path ai-engine).Path
    uv run --project ai-engine --frozen python ai-engine/scripts/check_tracing.py
    uv run --project ai-engine --frozen python ai-engine/scripts/evaluate_detectors.py

Use [the runbook](../operations/RELEASE.md) before running scripts/verify-offline.ps1 or scripts/verify-observability.ps1. The latter starts optional services and reconfigures the AI container for OTLP. Use [the detector report](DETECTORS.md) to interpret synthetic results.

## Evidence limits

These are local engineering checks. Full browser automation across authenticated screens, accessibility review, production traffic benchmarks, multi-node failover, restored backups, prolonged queue outages, production security assessment and live external delivery remain unverified. Mocks do not prove provider availability. No third-party account is required for default operation.

## Runtime verification

All nine core services reported healthy. PostgreSQL recorded successful Flyway migrations 1 through 4 on the local instance. The web shell loaded, its proxied Java-to-Python check passed and a request with invalid service credentials was rejected. The API metrics endpoint returned HTTP request measurements. A separate loopback receiver decoded three OTLP spans from the instrumented AI service.

During image extraction the database polling task exceeded its two-second socket timeout. There were zero unpublished rows at inspection. The local Compose override now allows 30 seconds for a read and 10 seconds for a connection. After the API restarted, the three application checks passed again and the API logged zero errors in a 40-second interval. This short observation does not establish sustained reliability.

[Selected verification output](verification.json) includes selected result lines and the associated log modification times. It omits credentials, full application logs and test accounts.

The optional observability deployment passed live checks after sequential image downloads. Promtool validated the scrape configuration and two alert rules. Prometheus returned up=1 for the Java target, Grafana reported a healthy database and returned dashboard sx-ops with four panels, and the OTLP collector logged received spans. No live alert notification was dispatched.

## Final local inference retest

After the local deadline change, the 18 Python, SDK and contract tests passed again in 43.31 seconds with the same warning. The rebuilt AI service reported healthy. A restricted synthetic prompt through POST /v1/inference with allow_cloud=false returned OK from Ollama smollm2:135m. The service reported 11 input tokens, 8 output tokens and 43,259 ms latency. This verifies a local request through the application. It does not guarantee that optional Cortex commentary will finish within its separate deadline. The full five-scenario HTTP suite was run before the deployment timeout adjustments.
