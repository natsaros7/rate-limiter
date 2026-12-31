# v1-measure Stage v1 measured: cost of the check, and the second-instance flaw — Tasks

## ▶ Resume here

- **State 2026-12-31:** tasks 1 to 4 are written, and tested without Docker. Next: their short check runs (`K6_SCALE=0.1`) once Docker is back.
- **Goal:** v1's latency cost, knee and wrong counts, from valid runs on one VM.
- **Before task 1:** `v1-memory-limiter` is done and the skeleton's load scripts and observability profile are in.
- **Load runs** (task 5) are done by the maintainer's session on the Mac: the factory has no k6 and cannot sample the VM.
- **Gates:** S1 spec lint, G1 build, G3 stack smoke, G4 observability.

Deploy impact: none

- [ ] 1 **Expected maximum.** `load/expected.js` with `node --test` cases from the design. Gate: S1 · after: none — [REQ-MSR-04]
- [ ] 2 **Load scripts and rule sets.** `load/lib.js`, `load/tight.js`, the two rule files, `load/two-instances.yml`, the start options in `scripts/stack-up.sh`. Gate: S1, G3 · after: 1 — [REQ-MSR-01] [REQ-MSR-02] [REQ-MSR-03] [REQ-MSR-05]
- [ ] 3 **Journal fields.** By hand, outside the factory, which may not edit shell scripts. `scripts/load.sh` records rule set, instances, share refused, overshoot and both totals. Gate: S1, G3, `bash -n scripts/load.sh` · after: 2 — [REQ-MSR-03] [REQ-MSR-04]
- [ ] 4 **Dashboard.** Overview panels per the requirement. Gate: S1, G4 · after: none — [REQ-MSR-06]
- [ ] 5 **Measure the milestone train.** Maintainer's session, nothing else running on the Mac: the five runs in the design's order, at most 3 attempts each, then stop and record the gap as an open question. Gate: S1; acceptance: valid entries only · after: 3, 4 — [REQ-MSR-03] [REQ-MSR-04] [REQ-MSR-05]
- [ ] 6 **Publish the results.** Maintainer's session. `releases/README.md` rows, "v1: what broke first", the README's v1 row, `STAGE=v1` on the train. Gate: S1 · after: 5 — [REQ-MSR-07]
- [ ] 7 **Story PR.** `### Behaviour`, `### Where to look`, `### Gates`, `### Review` blocks and the `Deploy impact:` line above · after: 6 — [REQ-MSR-07]
