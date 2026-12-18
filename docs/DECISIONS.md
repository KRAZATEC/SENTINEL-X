## Release update for phases 4 through 9

Outbox records and acknowledged Kafka delivery permit retries. Duplicate work is expected. Use evidence references instead of copying raw predictions through Kafka. Keep agent tools read-only, response effects local and external adapter invocation explicit. A compact lexical index avoids downloading a separate embedding model.

# Decision register | Phase 0

Phase 3 adds version-scoped telemetry, Flyway V3, Kafka reference delivery, a Python worker, health history, drift evidence and the private inference gateway. See [monitoring operations](api/MONITORING.md) and [ADR 0003](architecture/decisions/0003-monitoring.md) for current contracts and limits. Earlier phase notes below are historical.


[ADR 0002](architecture/decisions/0002-tenant-access.md) records the approved identity design and Phase 2 implementation decisions. Tenant roles cannot assign a platform administrator. Five tenant roles plus project grants cover local domain workflows.


Phase 0 design approved. ADR 0001 records boundaries. Existing sentinel-x containers and volumes require a distinct Compose name. Use sentinel-foundation. Kafka volume ownership is prepared by a one-shot init service. Infrastructure validation uses the PowerShell script instead of separate topic and bucket bootstrap scripts. Use private data ports. Separate worker credentials come later.


Phase 0 recommendations approved for foundation planning. Retain blueprint v1.0 unchanged. Record accepted decisions under docs/architecture/decisions during Phase 1.

| Issue | Proposed decision and verification |
|---|---|
| Two phase numbering schemes (§§21–25) | Track prompt phases P0–P9 as workstreams and blueprint milestones M1–M12 as acceptance gates. P1 ends at startup and contracts. P2 begins in week 2. M1 needs both. Integrate Kafka and UI incrementally to meet weekly gates |
| One event versus statistical drift | Use one new event to close a seeded, sufficiently populated window. A lone observation yields insufficient data. Test stable and shifted controls. Add one minimal correlation rule and incident view before widening detection |
| Missing result and progress paths | Add monitoring.evaluated.v1 for routine windows. Use scoped job status and cancellation APIs with durable checkpoints and reconciliation. Keep investigation.requested.v1 as the sole normal start trigger |
| Duplicate alerts and ambiguous severity | Share a result identity across topics. Correlate by tenant, project, entity, rule family and policy window. Java assigns severity using versioned rules. Define reopen, suppression and late-arrival rules before M5 |
| Tenant boundary | Organization is tenant. Add project grants beyond organization roles. Bind SDK keys and tools to project scope. Verify revocation during retrieval, streaming and queued execution |
| SDK and telemetry differ (§§7, 14) | Normalize at ingestion and test both examples. Add label and baseline APIs. Confirm target task types, consent, redaction and retention before storing real data |
| Local mode versus disconnected deployment | Local constrains inference. Offline also blocks other egress. Keep cloud access off by default. Hybrid cloud-first is explicit. Display snapshot age, queued deliveries and disabled features |
| Gateway versus monitored registry | Java manages two distinct catalogues and effective policy. Python gateway is a module, with separate execution capacity from detectors. Verify locality, tool support and model availability before routing |
| Infrastructure choices | Propose Kafka KRaft for local coordination, SSE for one-way updates, ECharts, Maven wrapper, npm and uv. Pin compatible versions after environment checks. Keep a single local broker explicitly development-only |
| Operational gaps | Add collector and trace storage to optional observability stack. Agree on log retention, SLOs, throughput, latency, backup recovery objectives and alert thresholds using measured workload |
| Release boundaries | No license grant, remote repository publication, paid deployment, external data transfer or production action assumed. Decide license, remote visibility, hosting, allowed providers, hardware and integration credentials before the affected work |

## Risk assessment

| Priority | Failure | Mitigation and proof |
|---|---|---|
| Critical | Cross-tenant evidence or cloud leakage | Reject stale authority, scope reads at source, redact and test disallowed routes with outbound capture |
| Critical | Unauthorized or repeated remediation | Recheck approval and target, enforce expiry and kill switch, test replay and unknown outcome reconciliation |
| High | Lost or duplicated asynchronous work | Outbox, unique receipts, backpressure, crash and replay tests, dead-letter recovery |
| High | False alerts, leakage in evaluation or invented explanations | Stable controls, minimum samples, held-out scenarios, reproducible references and invalid citation rejection |
| High | Slow local models, tool incompatibility, looping or missing offline assets | Benchmark configurable quantized models, enforce graph budgets, cache dependencies and test disconnected cold startup |
| High | Twelve-week scope and external dependencies | Protect the complete first workflow. Record blocked provider and adapter tests independently. Reforecast at M1, M6 and M9 |
| Medium to high | Storage growth and unreliable dashboards | Measure lag and size, batch and expire by policy, show stale timestamps and partition when justified |

The 12 weeks are a sequencing target. No team size, hardware budget, traffic distribution, thresholds or production SLA has been established.
