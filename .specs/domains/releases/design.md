# releases — Design (as-built)

> Paths `releases/`, `scripts/`, `load/`, `observability/`, `docs/load/`, `.github/`, `project.env`; grounded on `7e33632` 2026-12-31.
> Decisions: [ADR 0001](../../../docs/adr/0001-monorepo-with-release-trains.md), [ADR 0004](../../../docs/adr/0004-release-steps-from-a-script.md).

## Stack

Docker Compose, bash, k6, Prometheus, Grafana, cAdvisor, GitHub Actions, release-please.

## Behaviour

- Name, ports and the load limit come from `project.env`; `scripts/lib.sh` loads it for every script.
- Release: flow 2 in [`system/data-flows.md`](../../system/data-flows.md).
- `load/lib.js` is the harness and stays the same in every stage; `load/main.js` holds the traffic of the cost runs, `load/tight.js` the correctness run. `load/clients.js` and `load/expected.js` are plain functions, tested with `node --test`.
- A load run starts the released stack with overrides (`RULES`, `INSTANCES`, `CHECK=off` in `scripts/stack-up.sh`). They are never part of a train.
- Prometheus finds limiter-service through DNS, so every instance is its own series.

## Public interface

- **Scripts**: `stack-up.sh`, `stack-down.sh`, `smoke.sh`, `obs-check.sh`, `load.sh`, `release.sh`.

## Data

Prometheus volume `promdata`, kept by `stack-down.sh`.

## Config / ports

[`system/architecture.md`](../../system/architecture.md).
