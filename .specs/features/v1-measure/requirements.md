# v1-measure Stage v1 measured: cost of the check, and the second-instance flaw — Requirements

Status: Proposed (approved 2026-12-30, starts once v1-memory-limiter is done)

Tracker: none. Branch `orch/v1-measure/integration`. Size M.

## Why

- Verified 2026-12-30: the repo has no load scripts and no dashboards. The design asks every stage for two results, cost and
  correctness (`docs/superpowers/specs/2026-12-30-rate-limiter-design.md`, sections 1 and 7).
- The shortener's k6 suite, validity rules and journal are reused through the skeleton. What is new here: 429 is a correct
  answer, thousands of clients are needed, and "how many got through" has to be compared with a limit.
- The v1 story to tell is that a second instance doubles the limit. It must be shown by a run, because v2 is designed against it.

## User story

As the maintainer of a public system-design lab, I want v1's cost and its wrong counts measured on one machine, so that v2
has a finding to fix and a baseline to compare with.

## Requirements

| ID | Requirement | Acceptance |
|---|---|---|
| [REQ-MSR-01] | **k6 plays 10,000 known clients.** Keys `demo-00001` to `demo-10000`, a few of them taking most of the traffic, on `/api/search`. 200 and 429 are expected answers, reported apart; anything else is an error | `K6_SCALE=0.1 scripts/load.sh load` prints both counts and 0 errors |
| [REQ-MSR-02] | **Two rule sets, chosen at start.** `roomy` refuses under 1% of requests at the breakpoint's peak rate; `tight` refuses most. The journal entry names the one used | Stack started with each; the entry shows the name and the share refused |
| [REQ-MSR-03] | **The cost of the check is the difference between two runs.** The same load runs with the check and on an edge config without it; the entry gives added p50, p95 and p99 | Two valid entries that name each other |
| [REQ-MSR-04] | **Every tight run reports requests let through against the most allowed.** Per client: 200s counted by k6, compared with limit × windows that can start during the run. The total also matches the limiter's own `allowed` counter | The entry shows the largest overshoot, the clients over the limit, and both totals, equal |
| [REQ-MSR-05] | **A run with two instances shows the flaw.** The tight run is repeated with two limiter instances behind the edge; nothing in the released stack changes | An entry with overshoot near twice the limit, against none with one instance |
| [REQ-MSR-06] | **One dashboard shows both axes.** Decisions by rule and result, check latency, edge, limiter and demo-api CPU and memory, k6 rate | G4 green; screenshot in the journal entry |
| [REQ-MSR-07] | **v1's results are published with what broke first.** Stress, breakpoint and the two correctness runs on the milestone train, from valid runs only, at most 3 attempts each | Rows in `releases/README.md`, a "v1: what broke first" section, the v1 row in `README.md` |

## Out of scope

- Soak at full length, unless the breakpoint points at memory.
- Per-IP limits under load: all k6 traffic has one address (ADR 0003).
- The window-edge burst: shown with a controlled clock in v3, where the algorithms are compared.

## Open decisions

- None.
