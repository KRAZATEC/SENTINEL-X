# Investigation and response API

Use /api/v1 and the account, organization and write headers described in [Enterprise](ENTERPRISE.md). Project list requests below use ?projectId=UUID. Use /v3/api-docs on the Java listener for exact request schemas. The runnable sequence in tests/integration/test_operations.py uses separate authenticated sessions.

| Resource | Method | Purpose |
| --- | --- | --- |
| /documents | POST, GET | Add title, content and personal flag. Personal documents are excluded from Cortex. |
| /indicators | POST, GET | Register project intelligence with kind IP, DOMAIN, URL or HASH, source, confidence and expiry. Use trusted sources. |
| /telemetry/events | POST, GET | Record a signal. An exact current match with confidence at least 70 can create a high severity incident. Expired indicators do not trigger. |
| /detections | GET | Inspect detections. Use /detections/{id}/explanation for details. |
| /incidents/{id}/investigations | POST | Supply an objective of 1 to 512 characters. Save the returned job ID. |
| /investigations | GET | List jobs. Read /investigations/{id}, /steps or /report under the job. POST /investigations/{id}/cancel to stop outstanding work. |
| /response/actions | POST, GET | Propose with incidentId, actionType and reason or list project actions. GET /approvals provides the review list. |
| /response/actions/{id} | GET | Check state. POST to dry-run, approve, reject or execute under this path. |
| /ai/policy | GET, PUT | Organization controls responsesEnabled and localSummary. Provider eligibility is bounded by deployment settings. |
| /ai/providers | GET | Inspect configured providers. POST /ai/providers/health-check probes eligible inventories. |

## Trust and evidence

Java stores the requester and project with each job. The Python worker receives a reference. Java authorizes the internal service and rechecks access on tool calls. The graph reads the incident, evidence, recent project cases and permitted documents, then returns a structured report. Text in documents is untrusted. The tool set is fixed and cannot run shell commands. Verify evidence IDs and timestamps before accepting a hypothesis. Retrieval uses 256-dimensional feature hashing and pgvector. Common words and hash collisions can produce weak matches. Related cases are selected by recency.

Private FastAPI routes include POST /v1/embeddings and /v1/explanations/shap. TreeSHAP describes a fitted reference model on supplied examples. It cannot establish what caused an arbitrary deployed model's decision.

A proposal expires after 30 minutes. The proposer cannot authorize or execute their own request. A permitted second operator may review and execute it. Check dry-run eligibility and incident state again before execution. Disabling responses blocks execution. MODEL_ROLLBACK_SIMULATION records a local effect only. Local approval records do not automatically contact external systems.

## Integration boundaries

Install sdk/python in a Python environment. Import PredictionWrapper, ASGITiming, instrument_flask and Connector from sentinelx.integrations. Wrap a predict callable with the client and explicit encode/decode functions. Convert tensors to ordinary data, exclude identifiers and supply a valid event per prediction. Use a nonblocking timing observer with ASGI or Flask. Test the shape contract with your application before enabling collection.

Connector accepts kind github with owner/repo, slack with a channel, or prometheus with a trusted base URL as target. Provide tokens privately. Call check() explicitly and close() in a finally block. Prometheus query(expression) is read-only. GitHub issues and Slack posts require publish(title, text, approved=True). This is a caller assertion. A production dispatcher must verify server-side approval, prevent retries from duplicating writes and enforce a destination allowlist. No dispatcher or automatic notifications run here.
