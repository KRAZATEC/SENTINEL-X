## Release update for phases 4 through 9

The release adds two Kafka consumer processes sharing the AI image. The monitor evaluates versioned windows. Cortex uses a bounded LangGraph graph. Java owns the job state, access checks, evidence references and response transitions. See [operations](api/OPERATIONS.md).

# SENTINEL X | Phase 0 design review

Phase 3 adds version-scoped telemetry, Flyway V3, Kafka reference delivery, a Python worker, health history, drift evidence and the private inference gateway. See [monitoring operations](api/MONITORING.md) and [ADR 0003](architecture/decisions/0003-monitoring.md) for current contracts and limits. Earlier phase notes below are historical.


Phase 2 adds Spring Security, Flyway, JPA identity persistence, JDBC domain services, role permissions, project grants, manual incident management and model versions. [Service and database boundaries](architecture/decisions/0002-tenant-access.md) explain the design.


Phase 1 scope is the local status console, authenticated service probes, data services and contract definitions. The full architecture below remains the target. See IMPLEMENTATION_STATUS.md for verified behavior.


Proposed baseline against [blueprint v1.0](../SENTINEL_X_Overall_Project_Blueprint_and_Implementation_Plan.md), §§1–27. Approved design.

## Product and trust boundaries

An ML engineer registers a version, defines its input contract and selects a baseline. A collector submits predictions. An analyst can follow a change in a feature distribution from a chart to the detector version, windows, source records and incident. Cortex investigates competing explanations. A responder decides whether a scoped action may proceed. An auditor can reconstruct the decision even if the inference provider has disappeared.

The same pipeline accepts approved application, API, service and network events. Cached intelligence adds context with provenance and age. Offline deployments retain local monitoring, evidence and investigation. An outage of all language models leaves the deterministic path intact. Release one excludes unrestricted infrastructure access, foundation training, guarantees of detection, SIEM/EDR/APM replacement and premature Kubernetes deployment.

## Dependency map

    Browser ── HTTPS REST + authenticated SSE ──┐
    Python SDK / approved collectors ── REST ──┴─ Java modular monolith
        Java ── domain transaction + outbox ── Kafka ── Python analytics workers
        Python ── results + evidence references ── Kafka ── Java correlation
        Java ── incident + investigation request ── Kafka ── Python Cortex
        Cortex ── scoped reads ── Java APIs / filtered pgvector / MinIO
        Cortex ── Python gateway ── eligible local or cloud model
        Cortex ── validated report event ── Java review + action policy
        Java ── approved work ── Kafka ── Java adapters ── verified result
        Java ── committed state change ── SSE ── browser refetch

Java also uses authenticated FastAPI calls for capability checks and bounded synchronous queries. Python API and consumer processes share a package and image. Separate worker groups and concurrency budgets keep a slow generation from blocking telemetry. Java workers start as modules of one Spring application. No public Python administration surface. No inference dependency on the ingest, scoring, incident or approval paths.

## Responsibility and requirement matrix

| Boundary | Owns and delivers | Required inputs | Blueprint | Gate |
|---|---|---|---|---|
| COMMAND | React, TypeScript, Vite, Tailwind, accessible controls, ECharts, React Flow. Present state and submit commands | Java REST and SSE | 2–5, 13, 19 | M1–10 |
| Java identity and governance | Java 21, Spring Boot 3, Security, JWT, roles, tenant/project access, integration and provider configuration, audit | PostgreSQL, Flyway, Redis limits | 2, 4–6, 9, 11, 15 | M1 |
| OBSERVE registry and ingestion | Java model versions, baselines, validation, ingest receipts and query projections. Python SDK batches project-scoped writes | Project membership, schemas, object store, Kafka | 3, 7, 9, 12, 14 | M2–3 |
| OBSERVE analytics | Python 3.12, FastAPI, Pydantic, pandas, NumPy, Evidently and validated statistics. Quality, calibration, drift and history | Windows, model version, optional labels | 3, 7, 10 | M4 |
| DETECT | Python rules, statistical changes and evaluated ML scoring, reproducible evidence | Versioned detectors and scoped data | 3, 7, 10, 12 | M5 |
| INTEL | Java indicator catalogue and adapters. Python workers read approved snapshots and link indicators to observations | Source, retrieval time, confidence, expiry, approved events | 2–3, 11, 13–14 | M5–6 |
| Incident management | Java correlation, severity rules, assignment, lifecycle, evidence links and investigation authority | Detection events, scoped policy | 2–4, 9, 11–12 | M6 |
| AI Gateway | Python provider protocols, capability checks, policy enforcement, retries and usage | Java policy, secret references, eligible runtimes | 4–6, 10, 15, 18 | M7–8 |
| CORTEX | Python LangGraph execution, retrieval, citations, reports and proposals. Java controls start, cancel, visibility and acceptance | Authorized incident, evidence, optional inference | 3, 8–12, 15 | M8–9 |
| EXPLAIN | Python feature contributions, threshold traces, SHAP where supported, uncertainty and evidence summaries | Reproducible detector artifacts | 3, 7–8, 13 | M4–5, M10 |
| RESPONSE | Java typed catalogue, policy, dry runs, approvals, execution, verification, notifications and compensation | Scoped adapter, approved immutable parameters | 3, 9, 11–12, 15–16 | M10 |
| Platform | Docker Compose, PostgreSQL + pgvector, Redis, Kafka, MinIO, OpenTelemetry, Prometheus, Grafana, GitHub Actions | Version pins, local assets, secrets, capacity | 4–5, 11–12, 16–20 | M1, M11–12 |
| Verification and research | Test suites, measured comparisons, operating guides and reproducible demonstrations | All preceding workflows | 19–27 | M11–12 |

## Console and permissions

- Operations covers Overview, Live Monitoring, AI Observability, Model Registry, Anomaly Explorer and Threat Intelligence. Show service/provider state, mode, rates, lag, incident severity, trends and freshness. Search models by version, owner and environment. Model Health separates performance, drift, missingness, distributions and baseline comparison. Filter anomalies by time, project, detector and severity. Show indicator links for IP, domain, URL and hash, with ATT&CK mapping only where supported.
- Intelligence covers Cortex AI, Investigations, Evidence Explorer, Explainability and Knowledge Base. Include conversation, provider/model, cancellable progress, tool timeline, graph, citations, contradictions and missing evidence.
- Incident Center shows status, severity, owner, history, related signals and proposals. Response Center, Approvals and Audit Logs show scope, preconditions, dry run, decision and verified result.
- Administration covers Organizations, Users and Roles, Integrations, AI Runtime and System Settings. Show connection tests, model capabilities, sharing policy, fallback and offline readiness.
- Graphite and light themes, blue primary and violet secondary accents, semantic text and color, keyboard navigation, responsive tables, filters and loading, empty, error, stale and offline states. Source all values from APIs. Label fixtures explicitly.
- Platform Admin manages platform health and provider configuration. Organization Admin governs membership, projects and policies. Security Analyst manages scoped incidents. ML Engineer manages model versions and baselines. Incident Responder reviews permitted actions. Auditor / Viewer reads authorized reports, incidents and audit records. No implied cross-tenant evidence access. Enforce scope in Java and again at tool, stream, retrieval and artifact boundaries.

## Analytics contracts

1. Compare versioned baseline and current windows. Persist counts, feature type, window bounds, statistic, applicable p-value, effect size, warning, threshold, policy and implementation versions. Compare PSI, numeric KS, Jensen–Shannon, Wasserstein, categorical differences, missingness and schema changes. Evaluate ADWIN, Page-Hinkley and DDM only on appropriate streams. Input shift alone cannot establish concept drift.
2. Report throughput, errors, p50/p95/p99 latency, feature statistics, prediction distributions and confidence without labels. Join delayed labels by scoped prediction ID with provenance and coverage. Then compute task-appropriate classification metrics, confusion matrix, precision, recall, F1, accuracy, Brier score and calibration error where applicable, or regression errors. Preserve revisions.
3. Begin with one deterministic detector. Then evaluate scikit-learn Isolation Forest, batch LOF, labelled XGBoost and experimental PyTorch autoencoder. Keep raw scores detector-specific. Persist entity, time, interpretation, model, preprocessing, contributions, source and evidence. Distinguish statistical uncertainty, model probability and qualitative assessment.
4. Use seeded stable and shifted samples plus licensed data where suitable. Candidate sources include CIC-IDS2017/2018, UNSW-NB15, ToN-IoT and Credit Card Fraud Detection. Record origin, license, class balance, split strategy and limits. Fit preprocessing on training only. Measure precision, recall, F1, false positives, PR-AUC, delay, latency and throughput per scenario. Archive configuration and results.

## Gateway and Cortex

| Mode | Eligible routes | Exhausted routes |
|---|---|---|
| Local | Ollama or llama.cpp on approved local endpoints, local embeddings and retrieval. Disable cloud probes too | Mark degraded, defer eligible work |
| Cloud | Configured Groq or OpenAI-compatible endpoint after classification and redaction | Surface policy denial or unavailability |
| Hybrid | Local-first by default. Explicit policy may prioritize cloud. Every remote attempt requires permission, including fallback | Retain evidence and record failure without widening policy |

Java stores versioned platform and organization policies and provider metadata separately from credentials. Python resolves environment or secret-manager references. Intersect restrictions, classify the full assembled context including retrieved content, prohibit unknown sensitivity from remote routing and recheck before each transmission. Filter by mode, endpoint allowlist, tools, schema support, context length, vision if needed, model health and priority. Redact before egress. Offline deployment overrides routing. A provider name alone cannot establish locality.

Normalize async generate and health checks, messages, model, request ID, temperature, token budget, optional tools, content, tool calls, finish reason, usage and errors. Bound the total deadline, retries with jitter and breaker state. Record redacted policy decisions, latency, tokens when reported, model and provider. Never replay an action on inference retry. Use deterministic graph steps when a model lacks tools. Reject invalid output.

Cortex loads scope and objective, plans, gathers and deduplicates evidence, correlates, follows bounded gaps, checks competing hypotheses and returns a structured report for review. Read tools cover incident, metrics, drift, anomaly, related incidents, service logs, indicators, deployments and evidence. Report tools create summaries, references and typed recommendations. No shell, arbitrary SQL or infrastructure mutation. Validate arguments and permissions on each call. Budget steps, calls, retrieval count, tokens and wall time. Checkpoint and support cancellation. Without inference, expose facts and missing evidence with generation marked unavailable.

Index approved reports, model and detector documentation, runbooks, architecture and operations references and cached intelligence. Extract, chunk, embed locally and store source, revision and ACL metadata. Apply current tenant, project and document permissions before similarity selection. Record retrieved IDs. Treat text as untrusted data separate from instructions. Validate report ID, incident, status, findings, detector references, supporting and contradicting evidence, gaps, proposals and provider metadata against stored records and scope. Hypotheses stay provisional.

Java independently evaluates typed actions. Initial catalogue covers reports, internal tickets, configured notifications, review flags and safe diagnostics. Test rollback, test key disablement, test service isolation and test configuration changes stay simulated or approval-gated. Consequential actions require explicit policy, human approval bound to scope and parameter digest, expiry, least privilege, rate limits, kill switch, fresh preconditions, idempotency, verification, audit and compensation where supported. Reconcile unknown outcomes before retry.

## Target repository

Use the current SENTINEL workspace as the SENTINEL-X repository root, pending approval. Braces group siblings. This is a target inventory only.

    SENTINEL-X/
      frontend/
        public/
        src/{app,components,hooks,services,store,types,styles}/
        src/features/{dashboard,models,monitoring,anomalies,incidents,cortex,threat-intel,response,settings}/
        src/features/{auth,projects,investigations,evidence,explainability,knowledge,approvals,audit,integrations}/
        package.json, package-lock.json, Dockerfile
      backend-java/
        pom.xml, mvnw, mvnw.cmd, .mvn/, Dockerfile
        src/main/java/com/sentinelx/SentinelXApplication.java
        src/main/java/com/sentinelx/{config,common,auth,users,organizations,roles,projects,modelregistry,telemetry}/
        src/main/java/com/sentinelx/{incidents,investigations,threatintelligence,response,approvals,notifications,audit,integrations,policies,messaging}/
        src/main/resources/{application.yml,db/migration/}
        src/test/java/com/sentinelx/
      ai-engine/
        pyproject.toml, uv.lock, Dockerfile
        app/main.py
        app/{config,api,schemas,services,gateway,providers,rag,messaging,observability}/
        app/ml/{data_validation,drift,anomaly,classification,evaluation,explainability}/
        app/agents/{cortex,nodes,tools,prompts,graph.py,state.py}
        models/, tests/, scripts/
      sdk/python/{sentinelx/,tests/,pyproject.toml}
      infrastructure/{docker,kafka,postgres,redis,minio,otel,prometheus,grafana}/
      datasets/{raw,processed,synthetic}/
      models/{local,detectors}/
      docs/{architecture/decisions,api,events,database,security,research,operations}/
      docs/{ARCHITECTURE,API_REFERENCE,DATABASE_SCHEMA,DECISIONS,DEVELOPMENT_GUIDE,DEPLOYMENT_GUIDE,IMPLEMENTATION_STATUS}.md
      scripts/, tests/{contracts,integration,e2e,load,offline}/, .github/workflows/
      .env.example, .gitignore, docker-compose.yml, Makefile, README.md
      SENTINEL_X_Overall_Project_Blueprint_and_Implementation_Plan.md

Keep weights, restricted datasets, secrets, volumes and generated telemetry out of Git. Root models holds local artifacts, ai-engine/models holds packaging metadata. Keep controllers thin, business rules in domain services and DTOs separate from persistence. See [decisions](DECISIONS.md), [storage](DATABASE_SCHEMA.md), [interfaces](API_REFERENCE.md) and [milestones](DEVELOPMENT_GUIDE.md).
