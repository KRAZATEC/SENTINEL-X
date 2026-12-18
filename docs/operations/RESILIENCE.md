# Operations and external release handoff

## Inference

Use ./scripts/enable-hybrid.ps1 after building the AI image. Provide SENTINEL_OPENAI_API_KEY to the process through an approved secret store. The script accepts OPENAI_API_KEY as a fallback. It recreates the AI service and enables local trace export. Run the observability profile first. Avoid printing expanded configuration. The hybrid override must come last in any deployment that combines Compose files. A plain docker compose up can restore local defaults.

The private inference endpoint requires both classification public and allow_cloud true for a hosted request. OpenAI is first for those requests. Check response.provider to tell whether fallback occurred. Restricted and internal requests remain local. Cortex currently requests restricted summaries only. A provider inventory failure can mean a rejected key, a missing model or a timeout. Replace a rejected credential in the secret store and rerun the script. No secret belongs in the source archive.

## Notifications

    docker compose -f docker-compose.yml -f compose.inbox.yml up -d inbox
    Get-Content .local/inbox/notifications.jsonl -Tail 10 -Wait

The inbox polls Prometheus every ten seconds for firing rules. It groups alerts by their name, writes firing and resolution changes to local disk and saves the last active set. Create an empty .local/inbox/drill file for a synthetic cycle. The marker exercises the receiver after a successful poll. It does not induce a real outage. An operator must monitor this file. For external delivery bind an approved destination and verify receipt and retry behavior. No remote recipient is configured.

## Domain deployment

The intended deployment is one Linux Docker host with an operator-controlled DNS hostname. Reserve a host, point the hostname to its public address, restrict management access and confirm ports 80 and 443 are available. Set SENTINEL_DOMAIN to the bare hostname. Provision accounts privately before disabling registration. Verify backups and record the previous image digests before rollout.

    docker compose -f docker-compose.yml -f compose.hardened.yml -f compose.domain.yml config --quiet

This template replaces the exposed application ports with a Caddy edge and persistent certificate storage. It has only been validated as Compose configuration. It does not provision a host, DNS or external certificate. Before rollout pin the edge image digest and check the certificate, enrollment policy and authenticated sessions from the target network. Include compose.hybrid.yml last with a scoped key if hosted inference is required.

## Reproduction

    ./scripts/verify-enterprise.ps1 -Resilience
    npm.cmd ci --prefix frontend
    npm.cmd run build --prefix frontend
    ./scripts/verify-switch.ps1

The first drill stops only a generated test worker and uses synthetic accounts, Redis database 14 and a disposable PostgreSQL database. The switch drill needs a running API and a cached web image. It routes between that image and a copy serving the current frontend/dist. Check its output before removing any previous deployment. Use the same database schema for both app versions unless a separately verified migration reversal exists.

## Independent review brief

Request a reviewer outside the implementation team. Provide the source archive and checksum, disposable installation, test evidence and authorization boundaries. Review organization and project enforcement, token rotation, internal service identity, document access, evidence attribution, response approvals, provider routing, broker access, notification integrity and infrastructure secrets. Record reviewer identity, artifact hash, scope, exclusions, findings, severity, remediation and retest results. The automated dependency scan does not confer independent sign-off.
