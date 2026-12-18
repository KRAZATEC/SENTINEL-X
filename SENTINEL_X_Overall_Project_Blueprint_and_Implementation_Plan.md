# SENTINEL X

## Overall Project Blueprint & Implementation Specification

**Project type:** Hybrid AI Reliability, Observability, Threat
Intelligence and Incident Response Platform\
**Architecture:** Java enterprise backend + Python AI platform +
local/cloud LLM gateway\
**Primary operating modes:** Local / Cloud / Hybrid\
**Document status:** Engineering blueprint and implementation plan\
**Version:** 1.0

------------------------------------------------------------------------

# 1. Executive Summary

SENTINEL X is an enterprise-oriented platform for monitoring AI systems
and supporting security and reliability operations. It collects
telemetry from machine-learning models, APIs, services and approved
security data sources; detects anomalies and model degradation;
correlates events; investigates incidents with evidence-grounded AI
agents; explains findings; and coordinates controlled remediation.

The platform is designed to work in three modes:

1.  **Local mode:** all inference and platform functions that can run
    locally remain local. No cloud LLM calls are made.
2.  **Cloud mode:** configured remote inference providers are used.
3.  **Hybrid mode:** a policy-controlled router selects local or cloud
    inference. Local-first is the default recommendation, with cloud
    fallback only when explicitly allowed.

A core design rule is that deterministic monitoring and detection must
continue even when every LLM provider is unavailable. LLMs help
interpret evidence and coordinate investigations; they are not the
source of truth for metrics, anomaly scores, severity calculations,
authorization or action execution.

## 1.1 Product statement

> SENTINEL X observes AI and service behaviour, detects reliability and
> security signals, investigates incidents with traceable evidence, and
> coordinates safe, auditable responses.

## 1.2 Product goals

-   Monitor deployed ML models and AI-enabled services.
-   Detect data drift, concept drift, model degradation and operational
    anomalies.
-   Ingest and normalize application, API and approved network
    telemetry.
-   Correlate related signals into incidents.
-   Provide an AI-assisted investigation workflow with bounded tools.
-   Provide evidence-linked explanations and reproducible reports.
-   Support local LLM inference and remote API providers behind one
    interface.
-   Operate core monitoring and detection without internet access.
-   Provide approval-gated response actions and a complete audit trail.
-   Demonstrate enterprise Java, Python AI engineering, event-driven
    architecture, security and DevOps.

## 1.3 Non-goals for the first release

-   Replacing a full commercial SIEM, EDR or APM suite.
-   Autonomous unrestricted access to production infrastructure.
-   Training foundation models from scratch.
-   Guaranteeing detection of every attack or every type of model
    failure.
-   Claiming that an LLM-generated hypothesis is a verified root cause.
-   Kubernetes-based deployment before there is a demonstrated
    operational need.

------------------------------------------------------------------------

# 2. Users and Use Cases

## 2.1 User roles

  -----------------------------------------------------------------------
  Role                                Responsibilities
  ----------------------------------- -----------------------------------
  Platform Admin                      Platform configuration, providers,
                                      system health and user
                                      administration

  Organization Admin                  Organization settings, users,
                                      projects and policies

  Security Analyst                    Review alerts, investigate security
                                      events and manage incidents

  ML Engineer                         Register models, configure
                                      baselines and inspect model health

  Incident Responder                  Review recommendations and approve
                                      permitted response actions

  Auditor / Viewer                    Read-only access to incidents,
                                      reports and audit records
  -----------------------------------------------------------------------

Enforce authorization in the backend. Hiding a button in the frontend is
not access control.

## 2.2 Primary user journeys

### Journey A --- Register and monitor a model

1.  User creates a project.
2.  User registers a model and its version.
3.  User configures the input schema and baseline dataset.
4.  An SDK or ingestion endpoint sends prediction telemetry.
5.  The monitoring engine computes quality, latency and drift metrics.
6.  The dashboard shows current health and historical trends.

### Journey B --- Detect and investigate model drift

1.  Incoming features are compared with the reference distribution.
2.  A statistical detector crosses a configured threshold.
3.  The detection service emits a versioned event.
4.  The Java incident service creates or updates an incident.
5.  Cortex retrieves related metrics, deployments and prior incidents.
6.  The agent produces hypotheses linked to evidence IDs.
7.  A human reviews the findings and any proposed response.

### Journey C --- Investigate suspicious service activity

1.  An approved collector sends normalized service or network events.
2.  Detection rules and ML models score the events.
3.  Threat intelligence enriches supported indicators when available.
4.  Correlation groups related events.
5.  Cortex investigates using read-only tools.
6.  An analyst reviews the evidence and report.

### Journey D --- Offline operation

1.  The deployment runs with local database, cache, message broker and
    local model runtime.
2.  The AI Gateway is set to Local mode.
3.  Monitoring, statistical detection, ML detection and incident
    creation continue.
4.  Local RAG and a locally installed LLM support investigation.
5.  External threat lookups, cloud notifications and remote LLM calls
    are unavailable.
6.  Outbound tasks are queued or marked unavailable; they are not
    silently discarded.

------------------------------------------------------------------------

# 3. Functional Scope and Modules

## 3.1 SENTINEL COMMAND --- Unified Console

Purpose: one interface for platform operations.

Features: - Overview dashboard. - System and provider health. - Model
inventory and health. - Live telemetry and anomaly stream. - Incident
queue and incident details. - Investigation timeline and evidence
explorer. - Cortex assistant. - Threat intelligence records. - Response
approvals. - Audit log explorer. - Organization, user and integration
settings.

## 3.2 SENTINEL OBSERVE --- AI Observability

Purpose: monitor model and AI-service behaviour.

Capabilities: - Model registry and version tracking. - Prediction and
feature telemetry. - Reference/baseline dataset management. - Input
schema validation. - Latency, throughput and error monitoring. -
Prediction distribution monitoring. - Feature-level and aggregate
drift. - Ground-truth-based quality metrics when labels become
available. - Calibration and confidence monitoring. - Model health
status and historical comparisons.

Metrics: - Accuracy, precision, recall, F1 and confusion matrix when
labels exist. - Brier score and expected calibration error where
appropriate. - Prediction latency percentiles (p50, p95, p99). -
Throughput and error rate. - Missing-value rate. - Feature distribution
statistics. - Prediction class distribution. - Drift scores and detector
metadata.

Important: do not report accuracy when ground-truth labels are
unavailable. Distinguish observed proxy metrics from verified model
quality.

## 3.3 SENTINEL DETECT --- Anomaly and Reliability Detection

Detection families: - Statistical threshold and change detection. -
Isolation Forest for unsupervised tabular anomaly detection. - Local
Outlier Factor for suitable offline/batch use cases. - Autoencoder
experiments for reconstruction-based anomaly detection. - Supervised
classifier such as XGBoost when labelled data is available. - Rule-based
detection for known operational conditions.

Each detection result contains: - Detector name and version. - Entity
and source. - Timestamp and event window. - Score and score
interpretation. - Threshold and policy version. - Feature contributions
or supporting statistics. - Model version and evaluation metadata. -
Evidence reference.

Never compare raw scores from unrelated algorithms as if they shared one
scale. Normalize or calibrate scores only with a documented method.

## 3.4 SENTINEL INTEL --- Threat Intelligence

Capabilities: - Indicator records for IPs, domains, URLs, file hashes
and other approved types. - Source and retrieval timestamp. - Confidence
and expiry metadata. - Local cached intelligence snapshots. - Optional
online enrichment adapters. - MITRE ATT&CK technique mapping where
evidence supports it. - Indicator-to-event relationships.

Do not make online enrichment mandatory. Offline mode must use
previously synchronized data and clearly show its age and source.

## 3.5 SENTINEL CORTEX --- Investigation Agent

Purpose: orchestrate bounded, multi-step investigations.

Responsibilities: - Receive an incident and a defined investigation
objective. - Build an investigation plan. - Call read-only telemetry,
model, incident and intelligence tools. - Collect evidence with IDs and
timestamps. - Correlate observations. - Produce competing root-cause
hypotheses. - Identify missing evidence and uncertainty. - Recommend
next steps. - Generate a structured report.

Cortex must not: - Invent metrics, events, indicators or evidence IDs. -
Treat its own output as proof. - Execute arbitrary shell commands or
arbitrary SQL. - Bypass role checks or approval requirements. - Directly
modify production infrastructure. - send sensitive data to a cloud
provider without explicit policy permission.

## 3.6 SENTINEL EXPLAIN --- Explainability

Capabilities: - SHAP explanations for supported predictive models. -
Feature-level drift contribution. - Threshold and statistical test
explanation. - Detector metadata and model version display. -
Evidence-linked natural-language summaries. - Confidence and uncertainty
separation.

Distinguish: - Statistical confidence or detector output. - ML model
probability or score. - LLM-generated qualitative assessment.

These are not interchangeable.

## 3.7 SENTINEL RESPONSE --- Response Orchestration

Capabilities: - Typed response-action catalogue. - Policy evaluation. -
Approval workflow. - Dry-run mode. - Execution adapters with least
privilege. - Idempotency and retry handling. - Action result
verification. - Rollback or compensating action where supported. - Full
audit trail.

Initial safe actions: - Generate incident report. - Create an internal
ticket. - Send a configured notification. - Mark an incident for
review. - Run a non-destructive diagnostic.

Simulated or approval-gated actions: - Roll back a model to a prior
version in a test environment. - Disable a test API key. - Isolate a
test service. - Change a test deployment configuration.

Production-impacting actions require explicit administrator policy,
scoped credentials, human approval, precondition checks and post-action
verification.

------------------------------------------------------------------------

# 4. System Architecture

## 4.1 Logical architecture

``` text
                         USERS / OPERATORS
                                |
                         React Web Console
                                |
                      HTTPS / REST / WebSocket
                                |
                  JAVA SPRING BOOT APPLICATION
        +-----------------------+------------------------+
        |                       |                        |
   Authentication         Domain Services          API / SDK
   RBAC / Tenancy          Models / Incidents       Integrations
   Audit / Policies       Approvals / Response
        |                       |
        +----------- Event Producers / Consumers -------+
                                |
                         KAFKA EVENT BUS
                                |
              +-----------------+-----------------+
              |                                   |
        PYTHON AI ENGINE                    OTHER WORKERS
   +---------------------------+          Notifications
   | Telemetry processing      |          Reporting
   | Drift detection           |          Scheduled jobs
   | Anomaly detection         |
   | Explainability            |
   | Cortex / LangGraph        |
   | RAG and retrieval         |
   +-------------+-------------+
                 |
          SENTINEL AI GATEWAY
                 |
        Policy + Model Router
          /              \
   LOCAL PROVIDERS     CLOUD PROVIDERS
   Ollama               Groq
   llama.cpp            OpenAI API
          \              /
           Normalized LLM interface

 Shared infrastructure:
 PostgreSQL + pgvector | Redis | Object Storage
 OpenTelemetry | Prometheus | Grafana
```

## 4.2 Service ownership

Use a modular monolith for the Java domain backend initially and a
separate Python AI service. Do not split every Java module into its own
microservice.

  -----------------------------------------------------------------------
  Component                           Owns
  ----------------------------------- -----------------------------------
  React frontend                      User experience only; no trusted
                                      business decisions

  Java backend                        Users, organizations, projects,
                                      model registry, incidents,
                                      approvals, actions and audit

  Python AI engine                    Detector execution, model
                                      evaluation, explanations and agent
                                      execution

  AI Gateway                          Provider selection, inference
                                      policy, request normalization and
                                      fallback

  Kafka                               Durable asynchronous event
                                      transport

  PostgreSQL                          Transactional domain records and
                                      selected telemetry metadata

  pgvector                            Embedding retrieval

  Redis                               Cache, rate-limit counters and
                                      ephemeral coordination

  Object storage                      Datasets, reports and large
                                      evidence payloads
  -----------------------------------------------------------------------

Define data ownership. Avoid two services independently writing the same
business tables. Prefer Java-owned incident and approval records, with
Python publishing results and events.

## 4.3 Communication patterns

-   REST: user-facing commands, configuration and synchronous queries.
-   Kafka: telemetry events, detection results, investigation requests
    and completion events.
-   WebSocket or Server-Sent Events: live dashboard updates.
-   Object storage: large payloads and artifacts.
-   PostgreSQL: durable records and relationships.

Use REST for control-plane operations and Kafka for asynchronous
data-plane workflows.

------------------------------------------------------------------------

# 5. Technology Stack

  -----------------------------------------------------------------------
  Layer                   Selected technology     Purpose
  ----------------------- ----------------------- -----------------------
  Frontend                React, TypeScript, Vite Web application

  UI                      Tailwind CSS,           Design system
                          accessible component    
                          library                 

  Charts                  Recharts or Apache      Analytics
                          ECharts                 

  Graphs                  React Flow              Investigation and event
                                                  graphs

  Backend                 Java 21, Spring Boot 3  Enterprise application

  Security                Spring Security,        Authentication and
                          OAuth2/JWT              authorization

  Persistence             Spring Data JPA,        Domain persistence
                          Hibernate               

  Migrations              Flyway                  Versioned schema

  AI service              Python, FastAPI         AI APIs

  ML                      Scikit-learn, PyTorch,  Detection and
                          XGBoost                 evaluation

  Drift                   Evidently plus          Drift monitoring
                          validated statistical   
                          implementations         

  Explainability          SHAP                    Feature explanations

  Agents                  LangGraph               Stateful investigation
                                                  workflow

  Local inference         Ollama, optional        Offline LLM runtime
                          llama.cpp               

  Cloud inference         Groq API, optional      Remote LLM inference
                          OpenAI API              

  Embeddings              Local embedding model   Offline retrieval
                          by default              

  Database                PostgreSQL              Primary persistence

  Vector search           pgvector                Semantic retrieval

  Cache                   Redis                   Cache and ephemeral
                                                  state

  Messaging               Apache Kafka            Event streaming

  Object storage          MinIO locally;          Large artifacts
                          compatible cloud object 
                          store                   

  Observability           OpenTelemetry,          System health
                          Prometheus, Grafana     

  Packaging               Docker, Docker Compose  Reproducible deployment

  CI                      GitHub Actions          Build, test and release
  -----------------------------------------------------------------------

Pin compatible dependency versions during implementation. Do not assume
that a framework's newest major version is compatible with every
library.

------------------------------------------------------------------------

# 6. Local, Cloud and Hybrid LLM Design

## 6.1 Operating modes

### Local mode

-   Only local providers are eligible.
-   No cloud fallback.
-   Local embedding model and local vector store.
-   Local prompts, telemetry and retrieved evidence remain on the
    machine.
-   If local inference fails, return a clear degraded status and queue
    or retry eligible work.

### Cloud mode

-   Use configured cloud providers.
-   Enforce data classification and redaction policy before
    transmission.
-   Record provider, model, latency and usage metadata.
-   Do not store secrets or full sensitive prompts in ordinary logs.

### Hybrid mode

-   Local-first routing by default.
-   Cloud fallback only if administrator policy enables it.
-   Check data-sharing classification before any cloud request.
-   Use capability and availability checks.
-   Do not switch providers in a way that silently changes security
    policy.

## 6.2 Provider abstraction

Create a common interface so agents do not depend on a specific
provider.

``` python
from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Any

@dataclass
class LLMRequest:
    messages: list[dict[str, Any]]
    model: str
    temperature: float = 0.1
    max_tokens: int = 2048
    tools: list[dict[str, Any]] | None = None
    request_id: str | None = None

@dataclass
class LLMResponse:
    content: str
    provider: str
    model: str
    usage: dict[str, Any] | None = None
    tool_calls: list[dict[str, Any]] | None = None
    finish_reason: str | None = None

class LLMProvider(ABC):
    @abstractmethod
    async def generate(self, request: LLMRequest) -> LLMResponse:
        ...

    @abstractmethod
    async def health_check(self) -> bool:
        ...
```

Implement adapters: - `OllamaProvider` - `LlamaCppProvider` -
`GroqProvider` - `OpenAIProvider`

The adapter must normalize errors, timeouts, usage metadata and
supported capabilities. Do not assume every local model supports tool
calling or structured output equally well.

## 6.3 Model registry

Store provider configuration separately from secrets.

Suggested fields: - provider_id - provider_type - display_name -
endpoint - model_name - enabled - mode_eligibility - supports_tools -
supports_json_schema - context_window - timeout_seconds - priority -
health_status - last_health_check_at

Secrets belong in environment variables or a secret manager, never in
source control or plaintext database fields.

## 6.4 Routing algorithm

1.  Read organization and platform inference policy.
2.  Classify request data sensitivity.
3.  Determine required capability: tool calling, structured output,
    context length or vision.
4.  Filter eligible providers by selected mode.
5.  Check provider health and configured priority.
6.  Select an eligible provider.
7.  Apply timeout and bounded retry policy.
8.  If the request fails, consider fallback only if mode and data policy
    permit.
9.  Normalize the response.
10. Record provider metadata and a redacted audit event.

Do not retry non-idempotent tool execution simply because an LLM request
timed out. Separate inference retries from action execution.

## 6.5 Suggested configuration

``` yaml
sentinel:
  ai:
    mode: hybrid
    local-first: true
    cloud-fallback-enabled: false
    require-cloud-data-approval: true
    default-timeout-seconds: 60

    providers:
      ollama:
        enabled: true
        base-url: http://ollama:11434
        model: ${LOCAL_LLM_MODEL}

      groq:
        enabled: true
        api-key: ${GROQ_API_KEY}
        model: ${GROQ_MODEL}

      openai:
        enabled: false
        api-key: ${OPENAI_API_KEY}
        model: ${OPENAI_MODEL}
```

This is an illustrative application configuration. Validate it against
the actual configuration schema during implementation. Never commit real
credentials.

## 6.6 Offline readiness

A deployment is not offline-ready merely because Ollama is installed.

Before disconnecting internet access: - Download model weights and
tokenizer files. - Download embedding models. - Cache required packages
or build container images. - Synchronize threat-intelligence
snapshots. - Ensure database migrations are local. - Ensure frontend
assets are locally served. - Configure local DNS or service names. -
Disable cloud-only integrations. - Test with outbound network access
blocked.

Offline limitations must be visible in the UI: stale intelligence,
unavailable external notifications and disabled cloud inference must be
clearly indicated.

------------------------------------------------------------------------

# 7. AI and ML Engineering Specification

## 7.1 Telemetry schema

A prediction telemetry record should include:

``` json
{
  "event_id": "uuid",
  "organization_id": "uuid",
  "project_id": "uuid",
  "model_id": "uuid",
  "model_version": "v1.2.0",
  "event_timestamp": "2026-12-03T12:00:00Z",
  "request_id": "request-123",
  "features": {
    "feature_a": 0.72,
    "feature_b": 12,
    "feature_c": "category_1"
  },
  "prediction": {
    "value": "class_a",
    "probabilities": {
      "class_a": 0.91,
      "class_b": 0.09
    }
  },
  "latency_ms": 42,
  "status": "SUCCESS",
  "ground_truth": null
}
```

Validate schemas, cap payload sizes, reject malformed values and avoid
storing direct personal identifiers unless essential and authorized.
Provide configurable field redaction and retention.

## 7.2 Drift detection

Implement and compare: - Population Stability Index (PSI). -
Kolmogorov--Smirnov test for suitable numeric distributions. -
Jensen--Shannon divergence. - Wasserstein distance. - Categorical
distribution comparison. - Missing-value and schema-change monitoring.

For streaming or online concept drift, evaluate: - ADWIN. -
Page-Hinkley. - DDM where its assumptions fit the monitored signal.

For each run persist: - Reference window and current window. - Sample
sizes. - Feature name and type. - Statistic and p-value where
applicable. - Threshold and configuration version. - Detector
implementation and version. - Result and interpretation. - Warnings
about low sample sizes or invalid assumptions.

Do not treat statistical significance as operational importance. Use
effect size, sample size and practical thresholds together.

## 7.3 Model performance monitoring

When ground truth is available, calculate classification and regression
metrics appropriate to the task. Support delayed labels and record label
provenance.

When ground truth is unavailable, monitor proxy signals such as
prediction distribution, confidence, latency and error rates. Label them
as proxies, not accuracy.

## 7.4 Anomaly detection

Initial candidate algorithms: - Isolation Forest. - Local Outlier Factor
for batch or suitable scoring patterns. - Autoencoder for experimental
reconstruction scoring. - XGBoost for labelled classification. - Rules
and statistical thresholds.

Evaluation: - Precision, recall and F1 on labelled test sets. -
False-positive rate. - Precision-recall AUC for imbalanced classes. -
Detection delay. - Throughput and inference latency. - Performance by
dataset and scenario.

Use train/validation/test splits that avoid leakage. Keep preprocessing
fitted on training data only.

## 7.5 Explainability

-   SHAP for supported supervised models.
-   Feature distribution comparisons for drift.
-   Rule and threshold traces for deterministic detectors.
-   Evidence IDs for agent explanations.

Store the explanation artifact or reproducible reference, model version,
feature names and calculation metadata.

## 7.6 Data and evaluation plan

Candidate datasets: - CIC-IDS2017 and CIC-IDS2018 for network intrusion
research. - UNSW-NB15 for network classification. - ToN-IoT for
heterogeneous telemetry research. - Credit Card Fraud Detection for
model-monitoring experiments. - Controlled synthetic datasets for known
drift, latency and failure scenarios.

Respect dataset licenses and usage conditions. Document preprocessing,
class balance, limitations and data provenance. Do not present synthetic
data as real attack observations.

------------------------------------------------------------------------

# 8. Cortex Agent Architecture

## 8.1 Investigation graph

``` text
START
  |
Load incident and access policy
  |
Validate investigation scope
  |
Build investigation plan
  |
Collect evidence using bounded read-only tools
  |
Validate and deduplicate evidence
  |
Correlate events and metrics
  |
Are there evidence gaps?
  | yes
  +----> Run permitted follow-up tools ----+
  |                                        |
  no                                       |
  |                                        |
Generate hypotheses <----------------------+
  |
Check each hypothesis against evidence
  |
Generate structured investigation report
  |
Generate response recommendations
  |
Human review / approval
  |
END
```

Set a maximum number of graph steps, tool calls, tokens, wall-clock time
and retrieval results. Add cancellation and checkpointing.

## 8.2 Agent tools

Read-only tools: - `get_incident` - `get_model_metrics` -
`get_drift_results` - `get_anomaly_details` - `get_related_incidents` -
`get_service_logs` - `search_threat_indicators` -
`get_deployment_events` - `retrieve_evidence`

Report tools: - `create_investigation_summary` -
`attach_evidence_reference` - `recommend_response_action`

Action execution is not an ordinary LLM tool. The agent may request a
typed action proposal; the Java policy and approval service must
independently authorize execution.

## 8.3 Investigation output schema

``` json
{
  "investigation_id": "uuid",
  "incident_id": "uuid",
  "status": "COMPLETED",
  "summary": "Observed model input distribution change.",
  "findings": [
    {
      "finding_id": "F-001",
      "category": "DATA_DRIFT",
      "description": "Feature distribution changed.",
      "evidence_ids": ["EV-001", "EV-002"],
      "detector_result_id": "DR-001"
    }
  ],
  "hypotheses": [
    {
      "hypothesis_id": "H-001",
      "description": "A recent upstream data change may explain the drift.",
      "supporting_evidence_ids": ["EV-001"],
      "contradicting_evidence_ids": [],
      "status": "POSSIBLE"
    }
  ],
  "missing_evidence": [],
  "recommended_actions": [
    {
      "action_type": "MODEL_ROLLBACK_SIMULATION",
      "requires_approval": true,
      "reason": "Compare with the previous model version in a test environment."
    }
  ],
  "provider_metadata": {
    "provider": "ollama",
    "model": "configured-model"
  }
}
```

Validate this schema in code. Evidence IDs must resolve to stored
records. An LLM must not create authoritative detector results.

## 8.4 RAG design

Knowledge sources: - Internal incident reports. - Model documentation. -
Detector documentation. - Approved runbooks. - Architecture and
operational documentation. - Cached threat intelligence.

Pipeline: 1. Ingest approved documents. 2. Extract text and metadata. 3.
Split into sensible chunks. 4. Generate embeddings using a locally
available model. 5. Store vectors and access-control metadata in
pgvector. 6. Retrieve using tenant, project and permission filters. 7.
Rerank if appropriate. 8. Attach source references to agent context. 9.
Record retrieved document IDs in the investigation.

RAG must enforce tenant and document permissions before retrieval. Never
retrieve a document simply because its embedding is similar.

------------------------------------------------------------------------

# 9. Java Backend Design

## 9.1 Package structure

``` text
backend-java/
├── pom.xml
├── Dockerfile
└── src/
    ├── main/
    │   ├── java/com/sentinelx/
    │   │   ├── SentinelXApplication.java
    │   │   ├── config/
    │   │   ├── common/
    │   │   │   ├── exception/
    │   │   │   ├── response/
    │   │   │   ├── validation/
    │   │   │   └── security/
    │   │   ├── auth/
    │   │   ├── users/
    │   │   ├── organizations/
    │   │   ├── roles/
    │   │   ├── projects/
    │   │   ├── modelregistry/
    │   │   ├── telemetry/
    │   │   ├── incidents/
    │   │   ├── investigations/
    │   │   ├── threatintelligence/
    │   │   ├── response/
    │   │   ├── approvals/
    │   │   ├── notifications/
    │   │   ├── audit/
    │   │   └── integrations/
    │   └── resources/
    │       ├── application.yml
    │       └── db/migration/
    └── test/
        └── java/com/sentinelx/
```

Each domain package should contain relevant controllers, services,
repositories, entities, DTOs, mappers and tests. Keep controllers thin
and put business rules in services/domain logic.

## 9.2 Java engineering requirements

-   Java 21 LTS baseline.
-   Spring Boot 3.x compatible release.
-   Spring Security.
-   JWT or an OIDC-compatible authentication design.
-   Organization-scoped authorization.
-   Bean Validation.
-   Global exception handling.
-   Flyway migrations.
-   Spring Data JPA.
-   Transaction boundaries.
-   Kafka producers and consumers.
-   Redis integration where justified.
-   OpenAPI documentation.
-   Structured logging and trace correlation.
-   Unit and integration tests.
-   Testcontainers for infrastructure-backed tests.
-   Resilience4j or equivalent for bounded retries and circuit breakers.

## 9.3 API endpoint catalogue

Base prefix: `/api/v1`

### Authentication and users

-   `POST /auth/register`
-   `POST /auth/login`
-   `POST /auth/refresh`
-   `POST /auth/logout`
-   `GET /users/me`
-   `GET /users`
-   `PATCH /users/{userId}`

### Organizations and projects

-   `POST /organizations`
-   `GET /organizations`
-   `GET /organizations/{id}`
-   `POST /projects`
-   `GET /projects`
-   `GET /projects/{id}`
-   `PATCH /projects/{id}`

### Model registry

-   `POST /models`
-   `GET /models`
-   `GET /models/{id}`
-   `PATCH /models/{id}`
-   `POST /models/{id}/versions`
-   `GET /models/{id}/versions`
-   `GET /models/{id}/health`
-   `GET /models/{id}/metrics`
-   `GET /models/{id}/drift`

### Telemetry

-   `POST /telemetry/predictions`
-   `POST /telemetry/metrics`
-   `POST /telemetry/events`
-   `GET /telemetry/events`
-   `GET /telemetry/metrics`

### Detection

-   `POST /detections/run`
-   `GET /detections`
-   `GET /detections/{id}`
-   `GET /detections/{id}/explanation`

### Incidents

-   `GET /incidents`
-   `POST /incidents`
-   `GET /incidents/{id}`
-   `PATCH /incidents/{id}`
-   `GET /incidents/{id}/evidence`
-   `POST /incidents/{id}/investigations`

### Investigations

-   `GET /investigations/{id}`
-   `POST /investigations/{id}/cancel`
-   `GET /investigations/{id}/steps`
-   `GET /investigations/{id}/report`

### AI configuration

-   `GET /ai/providers`
-   `POST /ai/providers`
-   `PATCH /ai/providers/{id}`
-   `GET /ai/models`
-   `GET /ai/health`
-   `PUT /ai/policy`
-   `POST /ai/providers/{id}/health-check`

### Response and approvals

-   `GET /response/actions`
-   `POST /response/actions`
-   `GET /response/actions/{id}`
-   `POST /response/actions/{id}/approve`
-   `POST /response/actions/{id}/reject`
-   `POST /response/actions/{id}/execute`
-   `GET /approvals`
-   `GET /audit-logs`

Use pagination, filtering, request validation, consistent error formats,
idempotency keys for relevant commands and organization authorization on
every tenant-scoped endpoint.

------------------------------------------------------------------------

# 10. Python AI Engine Design

## 10.1 Package structure

``` text
ai-engine/
├── pyproject.toml
├── Dockerfile
├── app/
│   ├── main.py
│   ├── config/
│   ├── api/
│   │   ├── health.py
│   │   ├── monitoring.py
│   │   ├── drift.py
│   │   ├── anomalies.py
│   │   ├── explainability.py
│   │   ├── investigations.py
│   │   └── providers.py
│   ├── schemas/
│   ├── services/
│   ├── ml/
│   │   ├── data_validation/
│   │   ├── drift/
│   │   ├── anomaly/
│   │   ├── classification/
│   │   ├── evaluation/
│   │   └── explainability/
│   ├── gateway/
│   │   ├── interfaces.py
│   │   ├── router.py
│   │   ├── registry.py
│   │   ├── policies.py
│   │   └── fallback.py
│   ├── providers/
│   │   ├── ollama.py
│   │   ├── llamacpp.py
│   │   ├── groq.py
│   │   └── openai.py
│   ├── agents/
│   │   ├── cortex/
│   │   ├── graph.py
│   │   ├── state.py
│   │   ├── nodes/
│   │   ├── tools/
│   │   └── prompts/
│   ├── rag/
│   ├── messaging/
│   └── observability/
├── models/
├── tests/
└── scripts/
```

## 10.2 Python API groups

-   `GET /health/live`
-   `GET /health/ready`
-   `POST /v1/monitoring/evaluate`
-   `POST /v1/drift/evaluate`
-   `POST /v1/anomalies/score`
-   `POST /v1/explanations/generate`
-   `POST /v1/investigations`
-   `GET /v1/investigations/{id}`
-   `GET /v1/providers`
-   `POST /v1/providers/health-check`

Keep internal service APIs authenticated. A private Docker network is
not a substitute for service authentication and authorization.

------------------------------------------------------------------------

# 11. Database Blueprint

Use PostgreSQL as the primary transactional database. Use pgvector for
embeddings. Redis is a cache and coordination layer, not the system of
record.

## 11.1 Core tables

  -----------------------------------------------------------------------
  Table                               Important fields / purpose
  ----------------------------------- -----------------------------------
  organizations                       id, name, status, created_at

  users                               id, email, password_hash or
                                      identity_subject, status

  organization_members                organization_id, user_id, role_id

  roles                               id, name

  permissions                         id, permission_key

  role_permissions                    role_id, permission_id

  projects                            id, organization_id, name,
                                      environment

  monitored_models                    id, project_id, name, framework,
                                      owner

  model_versions                      id, model_id, version,
                                      artifact_uri, schema

  model_baselines                     id, model_version_id, dataset_ref,
                                      created_at

  prediction_events                   id, model_id, version_id,
                                      timestamp, payload_ref

  model_metrics                       id, model_id, metric_name, value,
                                      window

  drift_results                       id, model_id, feature, statistic,
                                      threshold, status

  detector_definitions                id, name, version, configuration

  anomaly_events                      id, detector_id, source, score,
                                      evidence_ref

  security_events                     id, project_id, event_type,
                                      timestamp, payload_ref

  threat_indicators                   id, indicator_type, value_hash,
                                      source, expires_at

  incidents                           id, organization_id, project_id,
                                      severity, status

  incident_evidence                   id, incident_id, evidence_type,
                                      source_ref

  investigations                      id, incident_id, status, provider,
                                      model

  investigation_steps                 id, investigation_id, step_type,
                                      status, output_ref

  response_actions                    id, incident_id, action_type,
                                      status, idempotency_key

  approvals                           id, action_id, approver_id,
                                      decision, decided_at

  audit_logs                          id, actor_id, action, resource,
                                      timestamp, metadata

  notifications                       id, recipient, channel, status,
                                      created_at

  provider_configs                    id, provider_type, model_name,
                                      enabled, policy

  documents                           id, organization_id, source,
                                      metadata

  document_chunks                     id, document_id, chunk_text,
                                      embedding
  -----------------------------------------------------------------------

## 11.2 Data practices

-   Use UUIDs or another consistent identifier strategy.
-   Add `organization_id` to tenant-owned data.
-   Index common filters: organization, project, model, status and
    timestamp.
-   Use UTC timestamps.
-   Use migrations for all schema changes.
-   Partition high-volume event tables when measured volume justifies
    it.
-   Apply retention and deletion policies.
-   Store large payloads in object storage and reference them from SQL.
-   Use row-level security only with a carefully tested session/tenant
    context design; application authorization remains mandatory.
-   Never expose database credentials to the browser.

------------------------------------------------------------------------

# 12. Kafka Event Architecture

## 12.1 Initial topics

  ------------------------------------------------------------------------------
  Topic                          Producer                Consumer
  ------------------------------ ----------------------- -----------------------
  `telemetry.predictions.v1`     SDK / ingestion API     Python monitoring

  `telemetry.metrics.v1`         Collectors              Monitoring workers

  `security.events.v1`           Collectors              Detection workers

  `detection.completed.v1`       Python AI engine        Java incident service

  `model.drift.detected.v1`      Python AI engine        Java incident service

  `incident.created.v1`          Java backend            Cortex worker,
                                                         notification worker

  `investigation.requested.v1`   Java backend            Python Cortex

  `investigation.completed.v1`   Python Cortex           Java backend

  `response.requested.v1`        Java backend            Response worker

  `response.completed.v1`        Response worker         Java backend

  `notification.requested.v1`    Java backend            Notification worker
  ------------------------------------------------------------------------------

## 12.2 Event envelope

``` json
{
  "event_id": "uuid",
  "event_type": "MODEL_DRIFT_DETECTED",
  "event_version": 1,
  "occurred_at": "2026-12-03T12:00:00Z",
  "organization_id": "uuid",
  "project_id": "uuid",
  "correlation_id": "uuid",
  "source": "sentinel-ai-engine",
  "data": {}
}
```

Use schema validation and versioning. Consumers must be idempotent.
Configure retries and dead-letter topics. Avoid putting secrets or
unnecessarily sensitive raw telemetry into Kafka messages.

------------------------------------------------------------------------

# 13. Frontend Blueprint --- SENTINEL COMMAND

## 13.1 Design direction

-   Dark graphite interface with a light theme option.
-   Electric blue primary accent and restrained violet secondary accent.
-   Clear semantic status colours.
-   High information density without clutter.
-   Consistent spacing, typography and component states.
-   Keyboard-accessible navigation and controls.
-   Responsive layouts.
-   Loading, empty, error, stale-data and offline states on every
    data-driven page.

## 13.2 Navigation

### Operations

-   Overview
-   Live Monitoring
-   AI Observability
-   Model Registry
-   Anomaly Explorer
-   Threat Intelligence

### Intelligence

-   Cortex AI
-   Investigations
-   Evidence Explorer
-   Explainability
-   Knowledge Base

### Incident Management

-   Incident Center
-   Response Center
-   Approvals
-   Audit Logs

### Administration

-   Organizations
-   Users and Roles
-   Integrations
-   AI Runtime
-   System Settings

## 13.3 Page specifications

### Overview

-   Health cards for services, models and providers.
-   Incident counts by severity.
-   Anomaly trend.
-   Model health summary.
-   Recent incidents.
-   Ingestion rate and processing lag.
-   Local/cloud/offline runtime status.

### Model Registry

-   Searchable model list.
-   Register/edit model workflow.
-   Version history.
-   Input schema.
-   Baseline association.
-   Owner and environment.
-   Model status.

### Model Health

-   Metric time series.
-   Feature drift table.
-   Prediction distribution.
-   Latency percentiles.
-   Missing values.
-   Baseline/current comparison.
-   Ground-truth quality metrics when available.

### Anomaly Explorer

-   Filters by time, project, detector and severity.
-   Event details.
-   Score explanation.
-   Feature contribution.
-   Related incidents.

### Threat Intelligence

-   Indicator list.
-   Source and freshness.
-   Related events.
-   MITRE technique mapping.
-   Offline snapshot status.

### Cortex

-   Investigation conversation.
-   Current execution status.
-   Tool-call timeline.
-   Evidence citations.
-   Provider/model badge.
-   Cancellation control.
-   Clear uncertainty and missing-evidence section.

### Incident Center

-   Incident list and filters.
-   Severity, status and owner.
-   Timeline.
-   Evidence.
-   Related events.
-   Investigation history.
-   Response proposals.

### Response Center

-   Pending approvals.
-   Action details and scope.
-   Dry-run result.
-   Preconditions.
-   Approve/reject controls.
-   Execution status.
-   Audit history.

### AI Runtime Settings

-   Local/cloud/hybrid mode.
-   Provider list.
-   Model selection.
-   Health checks.
-   Capability support.
-   Fallback policy.
-   Data-sharing policy.
-   Local model status.
-   Offline readiness checklist.

------------------------------------------------------------------------

# 14. Python SDK and Integrations

A small Python SDK makes the platform easier to demonstrate and
integrate.

Example intended developer experience:

``` python
from sentinelx import SentinelClient

client = SentinelClient(
    endpoint="http://localhost:8080",
    api_key="YOUR_PROJECT_API_KEY"
)

client.log_prediction(
    model="fraud-detector",
    version="1.0.0",
    features={
        "amount": 125.50,
        "merchant_category": "retail"
    },
    prediction={
        "label": "legitimate",
        "probability": 0.97
    },
    latency_ms=35
)
```

The SDK should support: - API-key authentication. - Batching. - Retries
with backoff. - Request timeouts. - Local buffering where configured. -
Schema validation. - Data redaction. - Correlation IDs.

Never put a privileged platform administrator key into a client SDK.

Future integrations: - OpenTelemetry collectors. - FastAPI and Flask
middleware. - Scikit-learn prediction wrappers. - PyTorch model
wrappers. - Common model-serving endpoints. - GitHub issue creation. -
Slack or email notifications. - Prometheus metrics ingestion.

------------------------------------------------------------------------

# 15. Security Architecture

Security must be a first-class part of the platform.

## 15.1 Authentication and authorization

-   Secure password hashing when using local credentials.
-   OIDC-compatible identity integration as an option.
-   Short-lived access tokens and refresh-token rotation.
-   RBAC and organization/project scoping.
-   Rate limits and account lockout controls.
-   MFA support as a future hardening feature.

## 15.2 Application security

-   Validate every request.
-   Enforce size and type limits.
-   Parameterized database access.
-   CORS allowlist.
-   CSRF protection where cookie-based authentication requires it.
-   Secure headers.
-   Dependency scanning.
-   Secrets outside source control.
-   Redacted structured logs.

## 15.3 AI security

-   Treat telemetry, documents and retrieved text as untrusted input.
-   Defend against prompt injection in retrieved documents.
-   Separate system instructions from retrieved content.
-   Allowlist tools and validate tool arguments.
-   Enforce access control inside every tool.
-   Limit agent steps, tokens and execution time.
-   Prevent arbitrary code, shell and SQL execution.
-   Require human approval for consequential actions.
-   Redact sensitive information before cloud inference.
-   Log provider and policy decisions without logging secrets.

## 15.4 Response security

-   Least-privilege action adapters.
-   Explicit action allowlist.
-   Approval expiry.
-   Idempotency keys.
-   Preconditions and postconditions.
-   Dry-run support.
-   Rate limits.
-   Kill switch.
-   Append-only audit design.
-   No unrestricted autonomous production remediation.

------------------------------------------------------------------------

# 16. API and Event Reliability

Implement the following cross-cutting behaviours:

-   Standard error response structure.
-   Request and correlation IDs.
-   Pagination and stable sorting.
-   Idempotency for create/execute operations.
-   Bounded retry with exponential backoff and jitter.
-   Circuit breakers for remote dependencies.
-   Dead-letter handling for failed events.
-   Outbox pattern for reliable database-to-Kafka publishing.
-   Consumer deduplication.
-   Graceful shutdown.
-   Health, readiness and liveness endpoints.
-   Explicit timeout budgets.
-   Backpressure and queue limits.

Do not promise exactly-once processing across all components. Design for
at-least-once delivery and idempotent effects.

------------------------------------------------------------------------

# 17. Repository Structure

Recommended monorepo:

``` text
SENTINEL-X/
│
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── app/
│   │   ├── components/
│   │   ├── features/
│   │   │   ├── dashboard/
│   │   │   ├── models/
│   │   │   ├── monitoring/
│   │   │   ├── anomalies/
│   │   │   ├── incidents/
│   │   │   ├── cortex/
│   │   │   ├── threat-intel/
│   │   │   ├── response/
│   │   │   └── settings/
│   │   ├── hooks/
│   │   ├── services/
│   │   ├── store/
│   │   ├── types/
│   │   └── styles/
│   └── package.json
│
├── backend-java/
│   ├── src/main/java/com/sentinelx/
│   ├── src/main/resources/
│   ├── src/test/java/
│   ├── pom.xml
│   └── Dockerfile
│
├── ai-engine/
│   ├── app/
│   ├── models/
│   ├── tests/
│   ├── scripts/
│   ├── pyproject.toml
│   └── Dockerfile
│
├── sdk/
│   └── python/
│       ├── sentinelx/
│       ├── tests/
│       └── pyproject.toml
│
├── infrastructure/
│   ├── docker/
│   ├── kafka/
│   ├── postgres/
│   ├── redis/
│   ├── prometheus/
│   ├── grafana/
│   └── minio/
│
├── datasets/
│   ├── raw/
│   ├── processed/
│   └── synthetic/
│
├── models/
│   ├── local/
│   └── detectors/
│
├── docs/
│   ├── architecture/
│   ├── api/
│   ├── events/
│   ├── database/
│   ├── security/
│   ├── research/
│   └── operations/
│
├── scripts/
├── tests/
├── .github/workflows/
├── .env.example
├── .gitignore
├── docker-compose.yml
├── Makefile
└── README.md
```

Do not commit model weights, datasets with restrictive licenses,
secrets, generated telemetry or local database volumes. Use Git LFS or
external artifact storage only where appropriate.

------------------------------------------------------------------------

# 18. Deployment Architecture

## 18.1 Local development

Docker Compose should run: - Frontend. - Java backend. - Python AI
engine. - PostgreSQL with pgvector. - Redis. - Kafka and its required
coordination components. - MinIO. - Ollama as an optional local
profile. - Prometheus and Grafana as an optional observability profile.

Use Docker profiles so a developer without sufficient RAM can run a
smaller setup.

## 18.2 Single cloud environment

A single cloud environment can host multiple separately containerized
services:

``` text
Cloud Environment
|
+-- Frontend
+-- Java API
+-- Python AI service
+-- Kafka or managed event broker
+-- Managed PostgreSQL
+-- Redis
+-- Object storage
+-- Monitoring
```

The local LLM runtime should normally remain on the user's workstation
or a dedicated GPU-capable machine. Do not assume a standard low-cost
cloud container can efficiently host a large local model.

## 18.3 Deployment profiles

-   `dev`: fast local development.
-   `test`: integration testing with disposable infrastructure.
-   `offline`: local services, local LLM and no external inference.
-   `cloud`: cloud inference and managed dependencies.
-   `hybrid`: local-first with policy-controlled cloud fallback.

------------------------------------------------------------------------

# 19. Testing Strategy

## 19.1 Java tests

-   Unit tests for domain services.
-   Controller and validation tests.
-   Authorization tests.
-   Repository tests.
-   Kafka integration tests.
-   Transaction and outbox tests.
-   Testcontainers for PostgreSQL, Redis and Kafka.

## 19.2 Python tests

-   Unit tests for drift calculations.
-   Detector evaluation tests.
-   Schema validation tests.
-   Provider adapter contract tests.
-   Agent graph tests with mocked tools.
-   RAG permission tests.
-   Offline inference tests.
-   LLM structured-output tests.

## 19.3 Frontend tests

-   Component tests.
-   Route and permission tests.
-   API error states.
-   Offline/degraded states.
-   Accessibility checks.
-   End-to-end user journeys.

## 19.4 Security tests

-   Tenant isolation.
-   Broken object-level authorization.
-   Token expiry and refresh.
-   Rate limiting.
-   Prompt injection test cases.
-   Tool permission enforcement.
-   Secret leakage checks.
-   Response approval bypass attempts.

## 19.5 End-to-end scenarios

1.  Register a model and send predictions.
2.  Trigger synthetic data drift.
3.  Verify a drift result is stored.
4.  Verify an incident is created.
5.  Start Cortex investigation.
6.  Verify every finding references real evidence.
7.  Disable the local LLM and verify deterministic monitoring continues.
8.  Disconnect internet and verify Local mode works.
9.  Verify Hybrid mode does not send restricted data to cloud.
10. Approve a test rollback and verify action audit history.

------------------------------------------------------------------------

# 20. Observability and Operations

Instrument all services with OpenTelemetry.

Key metrics: - API request rate and latency. - API error rate. -
Telemetry ingestion rate. - Kafka consumer lag. - Queue depth. - Drift
detector duration. - Anomaly scoring throughput. - LLM provider
availability. - LLM latency and token usage where available. - Agent
tool-call success/failure. - Investigation duration. - Failed response
actions. - Database connection pool use.

Use correlation IDs across frontend, Java, Kafka and Python. Do not put
secrets, raw prompts or sensitive telemetry into metric labels.

Define alerts for service failures, consumer lag, queue saturation,
provider failures and unusual error rates.

------------------------------------------------------------------------

# 21. Twelve-Week Implementation Roadmap

## Phase 1 --- Foundation (Weeks 1--2)

### Week 1: Project setup

-   Create GitHub monorepo.
-   Set up Java, Python and React applications.
-   Configure code formatting and linting.
-   Configure Docker Compose.
-   Start PostgreSQL, Redis and Kafka.
-   Create environment templates.
-   Write initial architecture decisions.

**Deliverable:** all services start locally with health endpoints.

### Week 2: Backend foundation

-   Authentication.
-   Organization and project management.
-   RBAC.
-   Database migrations.
-   API documentation.
-   Frontend shell and navigation.
-   Basic automated tests.

**Deliverable:** authenticated application with project management.

## Phase 2 --- Telemetry and monitoring (Weeks 3--4)

### Week 3

-   Model registry.
-   Model versions.
-   Input schemas.
-   Prediction telemetry endpoint.
-   Python SDK prototype.
-   Kafka ingestion.

### Week 4

-   Baseline management.
-   Drift detectors.
-   Model health calculations.
-   Historical metrics.
-   Dashboard integration.

**Deliverable:** real model monitoring and drift detection.

## Phase 3 --- Detection and incidents (Weeks 5--6)

### Week 5

-   Isolation Forest baseline.
-   Supervised classifier experiment.
-   Synthetic scenario generation.
-   Detector evaluation.
-   Anomaly evidence.

### Week 6

-   Incident lifecycle.
-   Event correlation.
-   Incident severity rules.
-   Evidence storage.
-   Incident UI.

**Deliverable:** detection-to-incident workflow.

## Phase 4 --- Dual-mode AI (Weeks 7--9)

### Week 7

-   LLM provider interface.
-   Ollama adapter.
-   Groq adapter.
-   Provider health checks.
-   Local and cloud configuration.

### Week 8

-   Routing policies.
-   Hybrid fallback.
-   Data classification and redaction.
-   Offline test environment.
-   Local embeddings and RAG.

### Week 9

-   LangGraph Cortex.
-   Read-only investigation tools.
-   Evidence-grounded report.
-   Agent checkpointing and limits.

**Deliverable:** local/cloud/hybrid investigation agent.

## Phase 5 --- Explainability and response (Week 10)

-   SHAP integration.
-   Drift explanation.
-   Response action registry.
-   Approval workflow.
-   Simulated remediation.
-   Audit trail.

**Deliverable:** explainable, approval-controlled response workflow.

## Phase 6 --- Hardening and release (Weeks 11--12)

### Week 11

-   End-to-end tests.
-   Security tests.
-   Load tests.
-   Offline resilience tests.
-   Failure injection.
-   Performance tuning.

### Week 12

-   Cloud deployment.
-   CI/CD.
-   Operational documentation.
-   Architecture diagrams.
-   Demo data and scenarios.
-   Portfolio README and demonstration video.

**Deliverable:** deployable release candidate with reproducible
demonstrations.

The schedule is an ambitious target for one developer. Prioritize a
complete vertical slice over shallow implementation of every module.

------------------------------------------------------------------------

# 22. Milestones and Acceptance Criteria

  -----------------------------------------------------------------------
  Milestone                           Acceptance criteria
  ----------------------------------- -----------------------------------
  M1: Foundation                      All core services start;
                                      authentication works

  M2: Registry                        Model and version can be registered

  M3: Telemetry                       SDK sends validated telemetry

  M4: Observability                   Drift and health metrics are stored
                                      and displayed

  M5: Detection                       Tested detector generates
                                      evidence-backed events

  M6: Incidents                       Events create and update incidents
                                      idempotently

  M7: AI Gateway                      Local and cloud adapters pass
                                      common contract tests

  M8: Offline                         Monitoring and local investigation
                                      work with outbound network blocked

  M9: Cortex                          Agent completes bounded
                                      investigations with evidence
                                      references

  M10: Response                       Approval-gated test action executes
                                      and is audited

  M11: Reliability                    Integration and security test
                                      suites pass

  M12: Release                        Deployment and demo can be
                                      reproduced from documentation
  -----------------------------------------------------------------------

Do not mark a milestone complete because a UI screen exists. It is
complete only when the underlying workflow works and has tests.

------------------------------------------------------------------------

# 23. Research and Portfolio Strategy

## Suggested research title

**"SENTINEL X: An Evidence-Grounded Hybrid Agentic Framework for AI
System Reliability Monitoring and Incident Investigation."**

Potential research questions: 1. How effectively do statistical and ML
detectors complement each other? 2. How does evidence-grounded agent
investigation compare with rule-based incident triage? 3. What are the
trade-offs between local and cloud LLM inference? 4. How does offline
operation affect investigation latency and quality? 5. Can a controlled
response workflow reduce manual investigation effort without weakening
authorization?

Evaluation dimensions: - Detection precision and recall. -
False-positive rate. - Drift detection delay. - Investigation completion
rate. - Evidence coverage. - Hypothesis quality assessed against
labelled scenarios. - Tool-call success rate. - Inference latency and
resource consumption. - Cloud cost per investigation. - Offline task
completion rate.

Publish reproducible experiments, configurations, limitations and
results. Do not claim improvements without measured baselines.

## Portfolio demonstrations

1.  **Drifting model:** inject controlled drift and show detection.
2.  **Anomaly investigation:** ingest test telemetry and explain an
    anomaly.
3.  **Cortex investigation:** show plan, tool calls, evidence and
    report.
4.  **Offline operation:** disconnect internet and complete a local
    investigation.
5.  **Approved remediation:** approve a test model rollback and verify
    it.

## Resume positioning

**SENTINEL X --- Hybrid AI Reliability & Threat Intelligence
Platform** - Engineered a hybrid Java/Python platform for AI model
observability, drift detection, anomaly detection and incident
investigation. - Implemented a provider-independent AI gateway
supporting local LLM inference and cloud APIs with policy-controlled
routing. - Built an evidence-grounded LangGraph investigation workflow
with bounded tools and human-approved response actions. - Designed
event-driven telemetry and incident processing using Kafka, PostgreSQL
and Docker.

Only include features and measured outcomes that you have actually
implemented.

------------------------------------------------------------------------

# 24. Risks and Mitigations

  -----------------------------------------------------------------------
  Risk                                Mitigation
  ----------------------------------- -----------------------------------
  Scope becomes too large             Deliver a vertical slice before
                                      expanding modules

  Local model too slow                Use smaller quantized models; make
                                      model size configurable

  Tool calling inconsistent           Capability tests and structured
                                      fallback workflows

  LLM hallucinations                  Evidence IDs, schema validation and
                                      deterministic facts

  False positives                     Threshold tuning and labelled
                                      evaluation

  Kafka complexity                    Start with a small topic set and
                                      local Compose profile

  Telemetry storage grows             Retention, batching, partitioning
                                      and object storage

  Cloud data leakage                  Classification, redaction and
                                      explicit policy

  Agent loops                         Step limits, timeouts, cancellation
                                      and checkpoints

  Dangerous remediation               Allowlisted adapters, approval and
                                      dry-run

  Offline dependencies missing        Pre-cache models, packages, images
                                      and intelligence

  Multi-tenant leakage                Organization-scoped authorization
                                      and isolation tests
  -----------------------------------------------------------------------

------------------------------------------------------------------------

# 25. Development Order: Exact First Tasks

Start implementation in this order. Do not begin with the dashboard
animations or the Cortex chatbot.

### Task 1 --- Create repository

-   Create `SENTINEL-X`.
-   Add the top-level directory structure.
-   Add README, license decision, `.gitignore` and `.env.example`.
-   Add architecture decision records under
    `docs/architecture/decisions/`.

### Task 2 --- Establish local infrastructure

-   Create Docker Compose for PostgreSQL, Redis and Kafka.
-   Add MinIO.
-   Add health checks and persistent volumes.
-   Add optional Ollama profile.
-   Verify all containers start and communicate.

### Task 3 --- Establish service skeletons

-   Generate Spring Boot application.
-   Generate FastAPI application.
-   Generate React + TypeScript application.
-   Add `/health/live` and `/health/ready`.
-   Add structured logging.

### Task 4 --- Establish contracts

-   Define API error format.
-   Define event envelope.
-   Define model telemetry schema.
-   Define incident schema.
-   Define provider interface.
-   Store schemas under `docs/api/` and `docs/events/`.

### Task 5 --- Implement authentication and projects

-   Build login and authorization.
-   Create organization and project entities.
-   Add tenant-scoped access tests.
-   Connect frontend login and project screens.

### Task 6 --- Implement the first vertical slice

-   Register one sample ML model.
-   Send one prediction event.
-   Store the event.
-   Calculate one drift statistic.
-   Generate one detection event.
-   Create one incident.
-   Display it in the dashboard.

Only after this vertical slice works should the team add more detectors,
providers and agent tools.

------------------------------------------------------------------------

# 26. Definition of Done

SENTINEL X v1.0 is ready for release when:

-   [ ] Authentication and authorization work.
-   [ ] Tenant boundaries are tested.
-   [ ] Model registration and versioning work.
-   [ ] Telemetry ingestion is validated and observable.
-   [ ] At least one drift detector and one anomaly detector are
    evaluated.
-   [ ] Incidents are created idempotently.
-   [ ] Evidence is persisted and traceable.
-   [ ] Local LLM inference works.
-   [ ] At least one cloud provider works.
-   [ ] Local, Cloud and Hybrid policies are enforced.
-   [ ] Offline mode works with outbound internet blocked.
-   [ ] Cortex completes bounded investigations.
-   [ ] Agent reports reference real evidence.
-   [ ] RAG enforces document permissions.
-   [ ] Response actions require appropriate authorization.
-   [ ] Audit events are recorded.
-   [ ] End-to-end tests pass.
-   [ ] Docker deployment is reproducible.
-   [ ] Documentation and demo scenarios are complete.

------------------------------------------------------------------------

# 27. Final Architecture Decision

The recommended final product is:

**SENTINEL X --- Hybrid AI Reliability, Observability & Threat
Intelligence Platform**

-   **Java 21 + Spring Boot:** enterprise backend, security, tenant
    management, incidents, approvals and business workflows.
-   **Python + FastAPI:** machine learning, drift detection, anomaly
    detection, explainability and agent execution.
-   **LangGraph:** bounded, stateful investigations.
-   **SENTINEL AI Gateway:** unified local/cloud model abstraction and
    routing.
-   **Ollama / llama.cpp:** local inference.
-   **Groq / OpenAI API:** optional cloud inference.
-   **PostgreSQL + pgvector:** transactional data and retrieval.
-   **Redis:** caching and ephemeral coordination.
-   **Kafka:** event-driven processing.
-   **React + TypeScript:** command centre.
-   **Docker:** local and cloud deployment.

The key architectural principle is:

> Detection must remain reliable without an LLM. Investigation must
> remain useful without the cloud. Remediation must remain controlled
> even when the AI is autonomous.

This is the blueprint to use as the source of truth for implementation.
Update it as architecture decisions are tested, rather than allowing the
documentation and actual codebase to drift apart.
