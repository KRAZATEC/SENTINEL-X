## Release update for phases 4 through 9

Build ai before starting either worker. Run [verification](reports/TEST_REPORT.md) and the [five walkthroughs](reports/DEMO.md). Use scripts/package.ps1 from the Git working tree after reviewing untracked files. The archive contains source without built images or weights.

# Development guide | M1a

Phase 3 adds version-scoped telemetry, Flyway V3, Kafka reference delivery, a Python worker, health history, drift evidence and the private inference gateway. See [monitoring operations](api/MONITORING.md) and [ADR 0003](architecture/decisions/0003-monitoring.md) for current contracts and limits. Earlier phase notes below are historical.


Phase 2 is installed locally. See [registration, project setup and tests](api/ENTERPRISE.md). Build api and web sequentially and run ./scripts/verify-enterprise.ps1 after the stack is healthy. That check uses a disposable database. Run ./scripts/verify-foundation.ps1 separately for infrastructure.


Use PowerShell 7 and Docker Desktop with Linux containers. Git is initialized in the existing workspace. No global Java or Python changes are required. The containers use Maven 3.9.9 with Java 21, Python 3.12 with uv 0.9.2 and Node 22. For native tools use matching runtimes. Preserve .env after first boot.

## Week 1 | local foundation

    ./scripts/setup.ps1
    docker compose config --quiet
    docker compose up -d --wait postgres redis kafka minio
    docker compose build ai
    docker compose build api
    docker compose build web
    docker compose up -d --wait
    docker compose ps
    Invoke-RestMethod http://127.0.0.1:8080/health/ready
    ./scripts/verify-foundation.ps1

Run setup only once. It refuses to replace existing credentials. On memory-constrained systems build one image at a time. The frontend runs at http://127.0.0.1:5173. API_PORT and WEB_PORT override the loopback mappings. Service names inside the Compose network are stable. The browser proxy uses /api. Run docker compose down to stop and retain data.

Use ./scripts/verify-foundation.ps1 -Restart only on this isolated development stack. It restarts PostgreSQL, Redis, Kafka and MinIO, verifies retained records, stops the Python service, checks for a 503 readiness response with 200 liveness, then starts it again and waits for recovery. Add -InfrastructureOnly to omit application checks or -ApplicationsOnly to skip storage checks. The script creates a small foundation_probe table, a MinIO bucket and temporary test fixtures. Failed runs may leave records or topics identified by a random UUID.

## Native checks

    ./backend-java/mvnw.cmd -f backend-java/pom.xml verify
    uv run --frozen --project ai-engine pytest ai-engine/tests tests/contracts
    uv run --frozen --project ai-engine ruff check ai-engine/app ai-engine/tests
    npm.cmd --prefix frontend ci
    npm.cmd --prefix frontend run lint
    npm.cmd --prefix frontend test
    npm.cmd --prefix frontend run build

Use npm run format in frontend, uv run ruff format in ai-engine and ./mvnw.cmd spotless:apply in backend-java for formatting. CI runs the native checks on Linux and validates Compose configuration. See IMPLEMENTATION_STATUS.md for actual results.

## Week 2 | P2 backend, finish blueprint M1

Add Flyway migrations, authentication, roles, organization and project services, audit, OpenAPI and frontend login, navigation and projects. Verify register/login, refresh rotation, logout, scoped project creation and retrieval, forbidden role and foreign tenant access with disposable infrastructure. M1 remains open until both weeks pass.

## Delivery map

P0 analysis precedes all work. P2 Java, P3 analytics, P4 messaging, P5 Cortex, P6 UI, P7 integrations, P8 assurance and P9 deployment follow feature dependencies. P4, P6, P7 and P8 begin with the earliest workflow that needs them.

| Week | Workstreams | Evidence required |
|---|---|---|
| 1 | P1 | M1a startup, contracts and failure recovery above |
| 2 | P2, P6, P8 | M1 authenticated project workflow |
| 3 | P2, P4, P7 | M2 register version and schema. M3 submit validated SDK event via Kafka and reject malformed or mis-scoped input |
| 4 | P2–4, P6 | M4 baseline, stored historical metrics and drift chart. Prove first end-to-end incident path before adding more detectors |
| 5 | P3–4, P7 | M5 evaluate anomaly detection on held-out scenarios, store evidence and link approved cached indicators |
| 6 | P2, P4, P6 | M6 complete Java severity, assignment, lifecycle, correlation and UI. Replay produces one incident and distinct evidence only |
| 7 | P3, P7 | M7 shared contracts for Ollama, llama.cpp, Groq and OpenAI-compatible adapters. Record live tests separately |
| 8 | P3, P5–7 | Prepare M8 with routing, redaction, offline assets, local embeddings, permission-filtered retrieval and runtime controls |
| 9 | P5–6 | M9 bounded investigation, cancellation and verified report. Close M8 only after a real disconnected investigation |
| 10 | P2–7 | M10 SHAP and drift traces, dry run, rejection, expiry, approved test rollback, verification and audit. Exercise integration adapters |
| 11 | P8 | M11 security, load, failure injection, offline and integration suites. Fix regressions and repeat |
| 12 | P9 | M12 reproduce deployment, CI/CD, operations, diagrams, portfolio README, labeled demo data, video and results. Record actual cloud verification status |

## Quality gates

- Java unit, controller, validation, repository, authorization, transaction, Kafka and outbox tests with Testcontainers for PostgreSQL, Redis and Kafka. Python schema, drift, scoring, provider contract, graph, structured output, RAG permissions and offline tests. Browser component, route, accessibility, degraded and end-to-end tests. SDK replay and batching tests.
- Run the §19.5 journey from registration through shifted telemetry, stored drift, one incident, investigation and real citations. Disable inference and repeat monitoring. Block outbound traffic for local investigation. Prove Hybrid denies restricted egress. Approve and verify an audited test rollback.
- Include object-level access, expired tokens, refresh replay, rate limits, malicious retrieved text, unauthorized tools, secret leakage and approval bypass cases. Build, scan and test at each milestone. Record commands, outputs, limits and unresolved items in IMPLEMENTATION_STATUS.md.
- Compare statistical and ML detectors, rule triage and Cortex, local and cloud execution, offline impact and approval effort. Measure completion, citation coverage, hypothesis quality against known scenarios, tool success, latency, resources, cost when known and offline completion. Reproduce drift, anomaly, Cortex, offline and test remediation demos. Publish only measured outcomes.
