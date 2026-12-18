![SENTINEL X | Monitor predictions. Investigate drift.](docs/banner.svg)

<div align="center">

[**Start locally**](#start-locally) · [**Run the demo**](#run-the-demo) · [**Follow an incident**](#follow-an-incident) · [**Explore the code**](#explore-the-code) · [**Review results**](#review-results)

[![Build workflow](https://github.com/KRAZATEC/SENTINEL-X/actions/workflows/ci.yml/badge.svg)](https://github.com/KRAZATEC/SENTINEL-X/actions/workflows/ci.yml)
**Java 21** · **Python 3.12** · **React 19** · **PostgreSQL + pgvector** · **Kafka**

</div>

What happens when a classifier keeps predicting “OK” while its inputs change? SENTINEL X compares incoming predictions with a reference sample, opens an incident when it detects drift, and lets an operator trace the finding back to the data.

**Local release candidate.** Monitoring and investigation work without a cloud account. Run the example below with 120 synthetic predictions on your own machine.

| I want to… | Start here |
| --- | --- |
| See a real drift alert | [Run the synthetic lab](#run-the-demo) |
| Connect a model | [Python SDK](sdk/python) · [Event format and baseline](docs/api/MONITORING.md) |
| Investigate an alert | [Cortex walkthrough](#follow-an-incident) · [API reference](docs/api/OPERATIONS.md) |
| Operate the stack | [Runbook](docs/operations/RELEASE.md) · [Recovery drills](docs/operations/RESILIENCE.md) |

## Start locally

Use Docker Desktop with Linux containers, Git and PowerShell 7. The first build downloads images and dependencies. The demo also uses uv.

<details open>
<summary><b>First installation · clone, build and launch</b></summary>

```powershell
git clone https://github.com/KRAZATEC/SENTINEL-X.git
Set-Location SENTINEL-X
if (!(Test-Path .env)) { ./scripts/setup.ps1 }
docker compose config --quiet
docker compose build ai
docker compose build api
docker compose build web
docker compose up -d --no-build --wait --wait-timeout 720
```

Open the [local console](http://127.0.0.1:5173) and choose **Create a local account**. Use a password with at least 12 characters. The demo creates its own organization and project.

</details>

<details>
<summary><b>Returning to an existing installation</b></summary>

From the repository root, start Docker Desktop and run the following.

```powershell
docker compose up -d --no-build --wait --wait-timeout 720
docker compose ps
```

Use `docker compose stop` to pause the core services. Keep the generated .env alongside the installation. Its secrets match the stored data.

</details>

<details>
<summary><b>Optional local model and dashboards</b></summary>

```powershell
docker compose --profile local-llm up -d ollama
docker compose exec -T ollama ollama pull smollm2:135m
./scripts/verify-offline.ps1
```

Model download needs network access. The verification script runs inference on an isolated Docker network. Enable local summaries under **AI runtime** if desired. On a slow CPU, Cortex can finish its evidence report before a summary is ready.

For [Grafana](http://127.0.0.1:3000), follow the [observability instructions](docs/operations/RELEASE.md). The [API schema](http://127.0.0.1:8080/v3/api-docs) is available with the default local configuration.

</details>

## Run the demo

From the repository root, run this once and enter the local credentials you just created.

```powershell
uv run --project ai-engine --frozen python scripts/demo-monitoring.py
```

Each run saves a new **Synthetic lab** organization, creates a model version and baseline, submits two batches, then revokes the temporary ingestion key. Refresh the console and choose **Synthetic lab → Synthetic monitoring → Open project → Monitoring**.

<details>
<summary><b>What should I see?</b> Compare the two batches</summary>

| Batch | Amount range | Predictions | Expected state |
| --- | --- | ---: | --- |
| Reference-like input | 0–59 | 60 | HEALTHY |
| Shifted input | 500–559 | 60 | DRIFT |

Both batches use the same prediction label. Select each bar to compare the input distributions. The shifted batch should open one incident. Accuracy stays unavailable until outcome labels arrive.

[Read the demo source](scripts/demo-monitoring.py) · [Try four more scenarios](docs/reports/DEMO.md)

</details>

## Follow an incident

```mermaid
flowchart LR
  A[Python SDK] --> B[Java API]
  B --> C[(PostgreSQL)]
  C --> D[Outbox publisher]
  D --> E[Kafka]
  E --> F[Monitor]
  F --> G{Drift?}
  G -->|No| H[Health history]
  G -->|Yes| I[Incident]
  I --> J[Cortex investigation]
  J --> K[Evidence report]
  K --> L[Human review]
  style I fill:#ffdfa1,color:#172435,stroke:#b57a11
  style K fill:#a5f3e2,color:#172435,stroke:#17896c
```

<details>
<summary><b>1 · Inspect the evidence</b></summary>

Open **Incidents** and find the drift case. Compare its evidence reference with the shifted monitoring window. Check which feature changed and whether missing data or delayed labels might affect the interpretation.

</details>

<details>
<summary><b>2 · Ask Cortex to investigate</b></summary>

Choose **Start Cortex** and enter “Which feature shifted, and what evidence supports that conclusion?” Open **Cortex** to follow the tool steps. Inspect the cited records and download the report. Add a shared runbook under **Knowledge** to explore retrieval. Personal documents are excluded.

</details>

<details>
<summary><b>3 · Review a response with a second operator</b></summary>

Under **Response**, propose a rollback simulation. A second authorized project member can review and execute the action. Inspect **Audit** for the recorded effect. The simulation leaves the deployed model untouched.

[Roles and access](docs/api/ENTERPRISE.md) · [Approval rules](docs/api/OPERATIONS.md)

</details>

## Explore the code

| Component | Responsibility | Source |
| --- | --- | --- |
| Console | Projects, monitoring, investigations and approvals | [React and TypeScript](frontend/src) |
| API | Authentication, tenant access and state transitions | [Spring Boot](backend-java/src/main/java/com/sentinelx) |
| Monitoring | Drift statistics, anomaly scoring and explanations | [Python ML](ai-engine/app/ml) |
| Cortex | Bounded investigations and evidence retrieval | [LangGraph](ai-engine/app/agents/cortex.py) |
| Delivery | Consumer retries and dead-letter handling | [Kafka workers](ai-engine/app/messaging) |
| Storage | Migrations, outbox and vector search | [SQL](backend-java/src/main/resources/db/migration) |

[Architecture](docs/ARCHITECTURE.md) · [Schema](docs/DATABASE_SCHEMA.md) · [Design decisions](docs/DECISIONS.md) · [Development](docs/DEVELOPMENT_GUIDE.md)

## Review results

<details>
<summary><b>Which detector caught more anomalies?</b></summary>

On a synthetic holdout of 500 clean examples and 50 anomalies, Local Outlier Factor caught one additional anomaly and raised four additional false alarms.

| Detector | Detected | False alarms | F1 |
| --- | ---: | ---: | ---: |
| Isolation Forest | 49 / 50 | 25 | 0.790 |
| Local Outlier Factor | 50 / 50 | 29 | 0.775 |

[Method and limits](docs/reports/DETECTORS.md) · [Raw metrics](docs/research/detectors.json)

</details>

<details>
<summary><b>What happened during the outage and load drills?</b></summary>

The local SDK submitted 10,080 synthetic predictions in 168 batches with zero submission errors. With the warm-up and outage cases included, 170 of 170 windows had stored results. A separate database restore recovered the same window count. The interrupted worker finished its pending batch 41.89 seconds after restart.

These were short workloads on one machine. Production capacity, recovery from host loss and independent security review remain open.

[Resilience report](docs/reports/RESILIENCE.md) · [Recorded output](docs/reports/resilience-results.json) · [Browser and TLS checks](docs/reports/PILOT.md)

</details>

<details>
<summary><b>Troubleshoot a blank dashboard or pending jobs</b></summary>

```powershell
docker compose ps
docker compose logs --tail 30 api monitor cortex
```

Check the selected organization and project first. If the worker has no Kafka assignment, check broker health and review the [recovery procedure](docs/operations/RELEASE.md). For a fresh checkout, build the AI image before starting either worker.

</details>

[Back to top](#start-locally) · [Verification report](docs/reports/TEST_REPORT.md) · [Implementation history](docs/IMPLEMENTATION_STATUS.md)
