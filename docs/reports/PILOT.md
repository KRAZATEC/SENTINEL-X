# Private staging verification

The pilot used synthetic data and local services on one Windows computer. Cloud access stayed disabled. The previous [release results](TEST_REPORT.md) describe the baseline. The [pilot runbook](../operations/PILOT.md) covers the new configuration.

| Check | Evidence |
| --- | --- |
| Java | Maven build succeeded with 2 tests and no skips. |
| AI, SDK and contracts | 19 passed in 27.32 seconds. The Starlette dependency emitted one AnyIO deprecation warning. |
| Worker recovery | A simulated lost Kafka assignment exercised recovery after 150 seconds and reset after successful reassignment. Both replacement workers reported healthy. No live broker outage was induced. |
| API and Kafka | 5 scenarios passed in 53.85 seconds and the OpenAPI check passed. Document storage initially returned 500. The embedding function now loads independently of the investigation graph at service startup. The rerun passed. Longer testing is needed to establish recurrence rates. |
| PostgreSQL recovery | A custom dump restored into a separate database. Source and restored counts matched for users (7), projects (3), incidents (3), investigations (1), response effects (1), documents (2) and monitoring windows (2). |
| HTTPS | A temporary gateway accepted the pinned certificate, served the console and status endpoint with HTTP 200, blocked registration with HTTP 403 and returned a content security policy. The separate Java enrollment flag compiled. Its disabled state was not directly tested behind the gateway. |
| Edge | Registration, organization creation, project creation, opening a project, reload, sign-out and subsequent sign-in passed on the isolated run. A refresh request aborted during navigation and the following refresh returned 200. |
| Accessibility | Axe reported no violations under the selected WCAG tags on login and the opened project. Other screens and manual keyboard and screen reader review remain open. |
| Concurrency | 20 successful status reads in five groups of four, with observed p95 of 225 ms. This sample says little about prediction ingestion or investigation capacity. |

The first combined run timed out waiting for the organization form after registration. The browser run passed separately with a fresh database, a separate Redis namespace and a longer browser wait. The cause of the timeout remains uncertain. The final script separates these checks. The individual checks ran before that final orchestration edit.

## Deployment decision

The developer console remains available for initial account creation because the working database had no users. The HTTPS gateway used for verification was temporary. The staging configuration and restricted signup are available for activation after enrollment. No external deployment was made. Optional dashboards and Ollama were restarted and all nine core services reported healthy.

Before production, test sustained ingestion, independent recovery from a host failure, real broker disruption, secret rotation and a full rollback. Obtain a security review, establish availability and recovery targets, and confirm operational alert delivery to an authorized destination. The current response effects are local and rollback remains simulated.
