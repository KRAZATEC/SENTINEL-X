# SENTINEL X implementation status

## Local release candidate · 18 December 2026

Read [current verification and known limits](reports/TEST_REPORT.md) first. The Phase 1 and 2 entries below describe earlier milestones. The user authorized continuous work through deployment and selected contract-only cloud verification. The release is scoped to one local host.

| Phase | Implemented changes | Evidence and remaining scope |
| --- | --- | --- |
| 3 · AI engine | ai-engine/app/ml, gateway, api, Java telemetry, migration V3, SDK and Monitoring.tsx | Stable and shifted windows, replay and delayed labels passed. [Synthetic comparison](reports/DETECTORS.md). No customer benchmark. |
| 4 · Event processing | Java outbox publisher, migration V4 and ai-engine/app/messaging | Kafka workers processed telemetry and investigation jobs. Retry tests passed. Dead-letter remediation is manual. |
| 5 · Cortex | app/agents/cortex.py and Java operations package | Live evidence, related cases, scoped vector retrieval, four tool steps, report and response authorization passed. Effects stay local. |
| 6 · Console | frontend/src/Workspace.tsx, Monitoring.tsx and Operations.tsx | Connected screens, builds and one frontend test. Full authenticated browser coverage is open. |
| 7 · Integrations | sdk/python/sentinelx/integrations.py and tests | Callable wrappers, ASGI and Flask instrumentation, Slack, GitHub and Prometheus adapters. No managed outbound dispatch or live third-party credentials. |
| 8 · Verification | tests/integration, ai-engine/tests, scripts/verify-enterprise.ps1, verify-offline.ps1 and tracing probe | Five HTTP scenarios and eighteen Python tests passed. Local inference worked on an isolated network with extended timeout. |
| 9 · Deployment | Docker Compose, compose.hardened.yml, infrastructure, scripts, README and docs | Local source distribution with verification and recovery instructions. No external infrastructure provisioned. |

Java remains the authority for identity, tenancy and mutations. Model text cannot authorize response execution. The services exchange scoped job identifiers. Documents are embedded locally. Measured evidence is separate from hypotheses and optional model commentary.

### Next engineering work

Address cold-start latency on low-memory hosts and repeat the suite under sustained load. Add authenticated browser regression coverage, replay tooling and a durable trace store. Before any public deployment perform the controls and recovery exercise in [the release guide](operations/RELEASE.md). Keep hosted inference disabled unless separately authorized.

## Phase 2 | Local Java backend and M1 complete

- [x] Spring Security bearer JWT, BCrypt, rotating HttpOnly refresh cookie, session replay revocation, logout, Redis authentication throttles and structured errors.
- [x] Organizations, membership roles, explicit project grants, project administration, role checks and append-only audit records.
- [x] Model and immutable version registry, manually opened incidents, controlled transitions, evidence reads, pagination and idempotency support on resource creates. Registry and versions satisfy the M2 API gate.
- [x] Login and registration screens, organization selector and creation, project list, create and edit controls, sign-out and retained system status.
- [x] Flyway versions 1 and 2 succeeded on the existing local database and a fresh temporary database. V1 initially failed on incomplete composite keys. Verified rollback before correction. No public-schema data was replaced.
- [x] Docker Compose API image built with Maven verify, two Java tests passed. Frontend format, TypeScript and lint passed. The web image completed npm test and production build. Both containers reached healthy state.
- [x] scripts/verify-enterprise.ps1 passed all three integration scenarios and checked generated OpenAPI. Coverage includes registration and login, malformed input, custom write header, rotation and replay, logout, lockout, organization isolation, immediate role and project changes, project idempotency, model versions, incident transitions and scoped audit reads. A connection timeout required a longer isolated database startup budget. The first HTTP attempt during a concurrent build timed out. The complete sequential rerun passed in 53.16 seconds of pytest execution.
- [x] Browser check confirmed sign-in and registration navigation. Authenticated operations were exercised via HTTP in a disposable database. Browser form submission, accessibility and visual regression tests remain open.

New backend-java/src/main/java/com/sentinelx/{auth,common,organizations,modelregistry,incidents}/, src/main/resources/db/migration/V1__identity.sql and V2__registry_and_incidents.sql, src/test/java/com/sentinelx/StageTest.java, frontend/src/{Workspace.tsx,api.ts}, scripts/verify-enterprise.ps1, tests/integration/test_enterprise.py, docs/api/ENTERPRISE.md and docs/architecture/decisions/0002-tenant-access.md. Updated backend-java/pom.xml, application.yml, docker-compose.yml, .env.example, ignored local .env, frontend/src/{main.tsx,style.css}, docs/api/incident.schema.json, README.md and all seven planning guides. No remote publication.

Local development only. No default login, verified email, platform-wide administration, distributed tracing or independent tamper-resistant audit storage. Main Compose still uses local owner credentials. Members, grants, audit, models and incidents have APIs. Their dedicated screens remain planned. No automated incident correlation or model scoring yet.

Next task is M3 validated prediction ingestion, Python SDK and Kafka delivery followed by Phase 3 monitoring and M4 baseline and drift evaluation. See [API and test guide](api/ENTERPRISE.md). Earlier gates below reflect their original session.

## Phase 1 · M1a local foundation

Architecture approved. M1a core stack built and exercised without a language model or provider keys. Full M1 remains open. Next work is Phase 2 authentication, authorization and tenant-scoped projects with Flyway, Spring Security, audit, API documentation and UI. No end-user authentication has been added yet.

### Session record

- [x] Phase 0 covered 27 blueprint sections, 28 table names and 11 initial topic names. Original blueprint unchanged.
- [x] Initialize Git on main. No commit, remote publication or license grant. Isolate new Compose project sentinel-foundation from existing sentinel-x containers and volumes.
- [x] Generate private .env using scripts/setup.ps1. Verify Git ignores the file. No system runtime changes.
- [x] Build ai, api and web separately and run docker compose up -d --no-build --wait. All seven core services reached healthy. The one-shot volume ownership helper exits successfully.
- [x] PostgreSQL vector distance of 5, database row, Redis string, MinIO object and Kafka message confirmed after restart. Initial Kafka consumer group timed out. Recovered original UUID by reading partition 0, then updated the verifier to use explicit assignment. This tests broker persistence and delivery, leaving consumer group behavior for P4.
- [x] Live console status via Nginx, five positive backend checks, authenticated Java-to-Python probe, invalid bearer rejection, readiness 503 and liveness 200 while AI stopped, readiness 200 after recovery.
- [x] Maven verify inside Java 21 image passed 1 test. Five pytest tests passed across FastAPI and JSON Schema contracts with one upstream Starlette/AnyIO deprecation warning. Ruff passed. Native npm lint and production build passed. Initial native Vitest worker startup timed out. Single-thread-pool configuration with one worker passed 1 test in Docker and Vite built successfully.
- [x] Compose configuration parsed with both optional profiles enabled. Ollama and observability containers were not started. CI defined but not run on GitHub.

### Build decisions and limits

8 GB host, Docker memory about 3.7 GiB, Intel integrated graphics. Use serial builds to reduce pressure. Host default Java was 8. Maven wrapper distribution corrected to 3.9.9 after PowerShell split the version argument. Container build uses Maven directly. Docker AI dependency download initially timed out, succeeded with bounded download concurrency and increased timeout. MinIO tag pull denied, so the existing local digest is pinned. Clean-machine pull remains unverified. Single Kafka broker and storage administrator accounts are local development settings only. The status view was tested over HTTP and with state tests. Browser appearance and accessibility remain to be verified.

### File inventory

New root README.md, Makefile, .gitignore, .env.example, docker-compose.yml and .github/workflows/ci.yml. Service sources, tests, Dockerfiles, manifests and locks under frontend/, backend-java/ and ai-engine/. Infrastructure in infrastructure/{postgres,kafka,minio,prometheus,grafana}/. PowerShell setup and verification in scripts/. Contracts in docs/api/ and docs/events/ with tests/contracts/test_contracts.py. Decision record docs/architecture/decisions/0001-service-boundaries.md. Updated docs/ARCHITECTURE.md, API_REFERENCE.md, DATABASE_SCHEMA.md, DEVELOPMENT_GUIDE.md, DEPLOYMENT_GUIDE.md, DECISIONS.md and this log. Local build logs and generated dependencies excluded from Git.

### Pending gates

- [ ] M1 authenticated organization/project workflows and tenant isolation.
- [ ] M2–4 registry, SDK, telemetry, evaluated drift and historical metrics.
- [ ] M5–6 evidence-backed anomalies, intelligence and idempotent incidents.
- [ ] M7–9 live provider tests, hybrid policy, disconnected operation, retrieval permissions and bounded Cortex.
- [ ] M10 audited response approvals and action verification.
- [ ] M11–12 security, resilience, tracing, deployment, documentation and reproducible demonstrations.

See [development instructions](DEVELOPMENT_GUIDE.md) for test commands and [decisions](DECISIONS.md) for constraints.

## Final M1a verification
Passed ./scripts/verify-foundation.ps1 -Restart in one complete run after correcting Kafka partition selection. All seven core containers healthy after recovery. Matched a single status response correlation ID in both Java and FastAPI logs. Local foundation complete. Optional provider and observability profiles remain untested at runtime.

Final checks confirmed seven healthy services and all five proxy checks. Git under the desktop account flagged the sandbox-owned repository. No persistent Git trust setting was changed. The workspace account verified .env exclusion.

## Private staging follow-up

Added enrollment controls, loopback TLS, Kafka recovery, separate embedding startup, database restoration and Edge checks. See [pilot results](reports/PILOT.md) and [operating instructions](operations/PILOT.md).

## Resilience verification

Added opt-in hybrid inference, a local alert inbox, domain template, timed SDK ingestion, worker interruption and web switching drills. See [current verification](reports/RESILIENCE.md).
