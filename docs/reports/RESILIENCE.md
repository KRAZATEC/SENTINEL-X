# Resilience and release evidence

## Load and interruption

Two bounded SDK workloads sent 60 synthetic predictions per request through the isolated Java API. The worker processed the batches through Kafka and PostgreSQL. Acceptance latency includes the client call and excludes asynchronous analysis.

| Clients | Duration | Accepted batches | Predictions | Submission errors | p95 acceptance |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 2 | 120.49 s | 78 | 4,680 | 0 | 797 ms |
| 6 | 30.01 s | 90 | 5,400 | 0 | 516 ms |

The test used paced bursts. These samples do not identify saturation or predict long-term capacity. The warm-up and interruption drill added two windows. A batch submitted while the disposable monitor was stopped remained pending and became healthy 41.89 seconds after restart.

## Failover and rollback

A temporary gateway routed to a candidate console built with patched dependencies. After the candidate container stopped, the gateway served the previous web image and the API status endpoint. The candidate was restarted. Nginx validated and reloaded a rollback configuration, and the previous upstream still served the console after the failover interval. This tested one host and the web layer. Java, Kafka and the database remained shared. Full host recovery, cross-version schema reversal and coordinated service rollback remain open.

## Security and deployment

The frontend registry audit reported four findings, one critical, two moderate and one low. Vite was updated to 7.3.8 and Vitest to 4.1.12, with lockfile fixes. The repeated npm audit reported zero findings in this dependency tree and the production build passed. No independent assessment or external sign-off occurred. See [the reviewer brief and deployment instructions](../operations/RESILIENCE.md).

The Compose domain template validated with a reserved placeholder. No public host, DNS record or public certificate was provisioned. The local inbox recorded SyntheticDeliveryCheck firing and resolved about ten seconds apart after polling Prometheus. This exercised live disk delivery through the running receiver. External delivery and a real incident trigger remain unverified.

## Inference

The gateway listed OpenAI and Ollama in hybrid mode. A direct Ollama inventory request returned HTTP 200. OpenAI returned HTTP 401 for its model inventory, so no paid prompt was sent. Replace the rejected credential to verify live hosted generation. Restricted Cortex commentary remains local. All 19 Python, SDK and contract tests passed after the hybrid timeout adjustment, with one existing deprecation warning.

## Final reconciliation

All 170 windows had stored results. A PostgreSQL dump restored into a separate database with matching counts across seven tables, including all 170 windows. This comparison checks counts only. It does not verify every value or establish off-host recovery.
