# edge — Design (as-built)

> Paths `edge/` and `demo-api/`, no version of their own: each train carries a copy (`scripts/cut-train.sh`), grounded on `7e33632` 2026-12-31.
> Decisions: [ADR 0002](../../../docs/adr/0002-decision-service-behind-the-edge.md), [ADR 0003](../../../docs/adr/0003-client-identity.md).

## Stack

nginx 1.31 alpine-slim twice: the edge (`edge/nginx.conf`) and demo-api, the fixed-answer API behind it (`demo-api/nginx.conf`). Both files are
mounted read-only (`releases/compose.template.yml:18-49`).

## Behaviour

Flow 1 in [`system/data-flows.md`](../../system/data-flows.md). `auth_request` asks limiter-service, then the edge forwards or refuses.

- The route decides what happens when the check fails: `/api/search` passes, `/api/login` closes. That is the only limiting policy the edge holds.
- An API key that cannot be a real one (over 64 characters, or outside letters, digits and `-`) is not sent to the check. Tomcat refuses
  oversized headers with 400, which counts as a failed check, so a huge key would otherwise let a search pass uncounted.
- The path sent to the check is a literal per route, never `$uri`: that is decoded, so an encoded line break could add headers or a second check.
- `/status/` exists for the smoke test: it reaches demo-api's fixed errors, no rule covers it, and it closes when the check fails.

## Public interface

- **HTTP**: the public entry point of the system.

## Data

None.

## Config / ports

Listens on 80, published on the port in `project.env:4`. A train mounts its own copies through `EDGE_CONF` and `DEMO_API_CONF`.
