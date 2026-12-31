# releases — Design (as-built)

> Paths `releases/`, `scripts/`, `load/`, `observability/`, `docs/load/`, `.github/`, `project.env`; grounded on `7e33632` 2026-12-31.
> Decisions: [ADR 0001](../../../docs/adr/0001-monorepo-with-release-trains.md), [ADR 0004](../../../docs/adr/0004-release-steps-from-a-script.md).

## Stack

Docker Compose, bash, k6, Prometheus, Grafana, cAdvisor, GitHub Actions, release-please.

## Behaviour

- Name, ports and the load limit come from `project.env`; `scripts/lib.sh` loads it for every script.
- Release: flow 2 in [`system/data-flows.md`](../../system/data-flows.md).
- `load/lib.js` is the harness and stays the same in every stage; `load/main.js` holds the traffic. Until the `v1-measure` story it asks for a path without a limit, so its numbers mean nothing.

## Public interface

- **Scripts**: `stack-up.sh`, `stack-down.sh`, `smoke.sh`, `obs-check.sh`, `load.sh`, `release.sh`.

## Data

Prometheus volume `promdata`, kept by `stack-down.sh`.

## Config / ports

[`system/architecture.md`](../../system/architecture.md).
