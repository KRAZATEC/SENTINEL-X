# Private pilot on Windows

This profile is designed for one trusted workstation, a small internal group and synthetic data. The default developer console on port 5173 allows account creation. The hardened profile replaces that listener with HTTPS on loopback port 8443 and removes the Java host port. It uses the same application data. Do not expose the developer listener to other machines.

## First enrollment and switch

Build the application as described in the README. Create named operator accounts on the developer console before closing enrollment. Do this only on a trusted workstation. Confirm sign-in before switching. The shared registration button in the staged UI will receive HTTP 403. Set up a local certificate once per installation with PowerShell 7.3 or newer. The existing workspace already has one. It lasts 30 days and is ignored by Git.

    if (!(Test-Path .local/tls/server.key)) { ./scripts/new-staging-certificate.ps1 }
    ./scripts/verify-tls.ps1
    $stage = @('-f','docker-compose.yml','-f','compose.hardened.yml','-f','compose.local-tls.yml')
    docker compose @stage config --quiet
    docker compose @stage up -d --no-build --wait --wait-timeout 720
    docker compose @stage ps

Use https://localhost:8443 with a client that trusts the local certificate. The verification script uses the public certificate for its own connection. Browsers will flag it until trusted. Use an organization-issued certificate and protect the private key before wider access. Keep using the same three Compose files for subsequent staging changes. Reverting to the default Compose configuration reopens registration and uses HTTP on loopback.

## Verification

With the default local services available, install the locked test dependencies and run the disposable checks from the repository root. Use Windows with Edge, Node 22, uv and Docker Desktop. Run only one pilot at a time. The suite creates unique databases and topics, uses Redis database 14 for the API suite and 13 for the browser run, and removes test containers and databases on exit. Kafka test topics may persist.

    npm.cmd ci --prefix tests/browser --ignore-scripts --no-audit
    ./scripts/verify-enterprise.ps1 -Pilot
    ./scripts/verify-enterprise.ps1 -BrowserOnly

The restore drill compares row counts across seven tables after pg_dump and pg_restore into a second database. It does not verify every value or back up external object storage. The browser run uses the default web configuration against an isolated API. The HTTPS smoke test uses a temporary gateway with signup closed. It does not change Windows certificate trust.

## Operations

The monitor and Cortex consumers exit after 150 seconds of continuous missing Kafka assignment during polling. Compose restarts the process. If a worker is unhealthy, inspect broker availability and group membership, then inspect pending rows and dead-letter records. A successful poll alone does not confirm that data has been analyzed.

For application rollback, retain the prior tested image digests and the matching configuration. Pause ingestion, take a consistent database and object-store backup, restore to an isolated target and confirm schema compatibility before switching. Keep the failed installation until reconciliation is complete. Do not use down -v for rollback.

Before admitting real data, establish acceptable data loss and downtime, test off-host restores, provision independently managed credentials, validate access and incident response, and run sustained tests with representative workloads. The local pilot cannot establish production capacity or high availability.
