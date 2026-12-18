# Phase 2 | Enterprise API

The local API is at http://127.0.0.1:8080/api/v1. The console uses a same-origin Nginx proxy at http://127.0.0.1:5173. Inspect generated operations at http://127.0.0.1:8080/v3/api-docs. Paths in this guide are relative to /api/v1.

## Request rules

Send X-Sentinel-Request with value 1 on every write, including registration, login, refresh and logout. Cross-site writes are rejected. Do not enable credentialed cross-origin requests. Use JSON bodies, a Bearer access token and the X-Organization-Id UUID header for tenant resources. Organization discovery, creation, self lookup and session routes omit the tenant header. URLs identify the resource, and the server verifies that it belongs to the specified organization.

Lists take page starting at 0 and size from 1 to 100, default 30. For organization, project, model, version and incident creation, supply a unique UUID Idempotency-Key. An exact retry within the actor scope returns the existing resource. Reuse with a different payload or target returns 409. Keep field order consistent across retries. Errors include request_id, correlation_id, code, message and field_errors. The X-Correlation-Id response header identifies the call. Expect 400 for malformed input, 401 for missing or invalid sessions, 403 for insufficient privileges, 404 for unavailable resources, 409 for conflicting state and 429 for throttling.

## Console walkthrough

1. Choose Create a local account and provide an email and a password of at least 12 characters, up to 72 UTF-8 bytes. Registration starts a session. There is no default administrator.
2. Create an organization. Its creator becomes that organization's administrator. Choose New project, enter a name and select DEVELOPMENT, TEST, STAGING or PRODUCTION. Verify the saved project after reloading.
3. Use the organization selector to switch contexts. Edit changes project name and environment. System status displays live infrastructure probes. Sign out invalidates the session.
4. Additional accounts register independently. An organization administrator can add a registered account with POST /users. Project grants, model and incident administration and audit reads are API workflows at this milestone.

## Session and access management

- POST /auth/register and /auth/login accept email and password. They return accessToken and expiresIn in seconds. GET /users/me returns id and email.
- POST /auth/refresh uses only the sx_refresh cookie and required request header. Omit an expired bearer. Replace both credentials after refresh. The cookie is HttpOnly, SameSite Strict and restricted to /api/v1/auth. POST /auth/logout requires the current bearer, revokes that session and clears its cookie.
- POST /organizations accepts name. GET /organizations returns memberships including role. GET /organizations/{id} verifies membership.
- POST /users accepts email and role for an existing account. GET /users lists members. PATCH /users/{userId} accepts role. DELETE /users/{userId} removes only this membership and its project grants. Administrators cannot change or remove their own membership.
- GET and POST /projects, GET and PATCH /projects/{id}. Both writes require name and environment. PUT or DELETE /projects/{id}/members/{userId} with no body grants or withdraws project access.
- ORG_ADMIN has all projects and manages members. All other roles need an explicit project grant to read a project. ML_ENGINEER can write models. SECURITY_ANALYST and INCIDENT_RESPONDER can open and transition incidents. AUDITOR can inspect organization audit history. GET /audit-logs is restricted to ORG_ADMIN and AUDITOR. Platform-wide elevation is never granted by tenant APIs.

## Model and incident management

- GET or POST /models?projectId={uuid}. Creation and PATCH /models/{id} accept name and framework. GET /models/{id} returns the registry entry. GET or POST /models/{id}/versions retrieves or registers immutable versions. Body fields are version, inputSchema (a feature-name map with NUMBER, STRING or BOOLEAN types) and optional artifactUri (s3 URI). Artifact references are metadata only.
- GET or POST /incidents?projectId={uuid}. Creation takes title and severity (LOW, MEDIUM, HIGH or CRITICAL). GET /incidents/{id} includes evidence_ids. GET /incidents/{id}/evidence lists stored links. PATCH /incidents/{id} takes status and optional ownerId with incident write access in that project. OPEN progresses to INVESTIGATING, then RESOLVED and CLOSED. RESOLVED may return to INVESTIGATING. CLOSED is terminal. Invalid or conflicting transitions return 409.
- This phase accepts manual incidents. Monitoring results, event correlation, evidence ingestion, Cortex and response approvals have their own later gates.

## Operations

Use PowerShell 7 in the repository root. New installs run ./scripts/setup.ps1 once. Existing Phase 1 installations need a new 32-byte hexadecimal JWT_SECRET in .env. Preserve the existing database credentials. This workstation has already been updated.

    docker compose build api
    docker compose build web
    docker compose up -d --wait
    ./scripts/verify-enterprise.ps1

The test script needs uv and the running development infrastructure. It uses the latest built API image, creates a unique temporary database, initializes pgvector, starts a temporary loopback-only API and runs pytest. It removes its temporary container and database on exit. Redis database 14 is reserved for expiring test rate counters. Do not run against a production cluster.

Use COOKIE_SECURE=true behind HTTPS. Local Compose defaults to false for loopback HTTP. JWT signing is independent from AI service authentication. Replace the local database owner login with separate migration and runtime roles, provision managed secrets, isolate proxy clients for rate limits and add email verification before opening registration outside local development. Protect API documentation and metrics at the deployment boundary.
