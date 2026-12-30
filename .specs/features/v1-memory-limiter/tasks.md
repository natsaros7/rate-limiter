# v1-memory-limiter Stage v1: one limiter, counts in memory — Tasks

## ▶ Resume here

- **Goal:** a stack where nginx asks limiter-service on every request, and one instance limits correctly from memory.
- **Before task 1:** the repo skeleton and the Specter kit are in, and the maintainer has approved this spec.
- **Gates:** S1 spec lint, G1 build, G3 stack smoke.

Deploy impact: first compose stack and first limiter-service image; the train job gets its first real train.

- [x] 1 **ArchUnit rules.** By hand, outside the factory (guarded path); ADRs 0002 and 0003 are written with this spec. `ArchitectureTest` with the skeleton's rules for this package; each one applies from the first class in its layer, so later tasks never edit this file. Gate: S1, G1 · after: none — [REQ-MEM-04] [REQ-MEM-06] [REQ-MEM-07]
- [x] 2 **Domain: rules, clients, fixed window.** `Rule`, `RuleBook`, `ClientId`, `Decision`, `FixedWindow` with unit and property tests. Gate: S1, G1 · after: 1 — [REQ-MEM-01] [REQ-MEM-03] [REQ-MEM-05] [REQ-MEM-12]
- [x] 3 **In-memory store.** `QuotaStore` port and `InMemoryQuotaStore` with sweep and cap; the many-threads test. Gate: S1, G1 · after: 2 — [REQ-MEM-02] [REQ-MEM-11]
- [ ] 4 **Client lookup and configuration.** `ClientResolver`, `LimiterProperties`, default rules in `application.yml`, `@EnableScheduling` and `CounterSweepIT`. Gate: S1, G1 · after: 3 — [REQ-MEM-04] [REQ-MEM-11] [REQ-MEM-12]
- [ ] 5 **Check endpoint and metrics.** `CheckService`, `CheckController`, exception mapping, headers, `limiter_decisions_total`, `MetricsIT`. Gate: S1, G1 · after: 3, 4 — [REQ-MEM-03] [REQ-MEM-06] [REQ-MEM-11] [REQ-MEM-13]
- [ ] 6 **Edge, demo-api and the smoke test.** By hand, outside the factory: G3 runs `scripts/smoke.sh`, so the factory may not edit it, and the edge cannot land without it. `edge/nginx.conf`, `demo-api/nginx.conf`, the compose services and every `scripts/smoke.sh` case in the requirements. Gate: S1, G1, G3 · after: 5 — [REQ-MEM-07] [REQ-MEM-08] [REQ-MEM-09] [REQ-MEM-10]
- [ ] 7 **Gate green.** `python3 .specs/kit/scripts/gates.py` on the integration branch: S1, G1 and G3 exit 0 · after: 6 — [REQ-MEM-01] [REQ-MEM-02]
- [ ] 8 **Spec and README sync.** Domain specs for limiter-service and edge; README diagram, v1 row and run steps · after: 7 — [REQ-MEM-06] [REQ-MEM-07]
- [ ] 9 **Story PR.** `### Behaviour`, `### Where to look`, `### Gates`, `### Review` blocks and the `Deploy impact:` line above · after: 8 — [REQ-MEM-01] [REQ-MEM-08] [REQ-MEM-10]
