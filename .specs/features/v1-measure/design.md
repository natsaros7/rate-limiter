# v1-measure Stage v1 measured: cost of the check, and the second-instance flaw — Design

Risk: low for the product, high for the claims: a wrong expected maximum would publish a wrong number. The arithmetic gets its own tests.

- **Touches:** `load/` `scripts/load.sh` `observability/` `releases/README.md` `docs/load/README.md` `README.md`

## Approach ([REQ-MSR-01] [REQ-MSR-02] [REQ-MSR-03] [REQ-MSR-04] [REQ-MSR-05] [REQ-MSR-06] [REQ-MSR-07])

| Where | What |
|---|---|
| `load/lib.js`, `load/clients.js` | Client picker, the skeleton's arrival-rate steps, expected statuses 200 and 429, a counter for each, and one for searches let through without a check, which look like a success. No tag per client: 10,000 series would cost k6 its memory [REQ-MSR-01] |
| `load/tight.js` | Correctness run: 200 clients (`demo-00001` to `demo-00200`, all pro keys), picked at random, each at about three times its limit, for 175 s: three windows, not a fourth. In a fixed order the edge's round robin could tie a client to one instance and hide the flaw. Few enough to keep one 200-counter per client [REQ-MSR-04] |
| `load/expected.js` | `maxAllowed(limit, window, first, last)`: limit × the most windows that can start between a client's first and last request, which is `floor((last - first) / window) + 1`. Plain function, tested with `node --test` [REQ-MSR-04] |
| `load/rules-roomy.yml`, `load/rules-tight.yml` | Spring config mounted into limiter-service by a compose override. The released defaults do not change [REQ-MSR-02] |
| `scripts/stack-up.sh` | `RULES`, `INSTANCES` and `CHECK=off`. The last one makes the baseline's edge config by dropping the `auth_request` lines from the stack's own, so the two cannot drift apart [REQ-MSR-02] [REQ-MSR-03] [REQ-MSR-05] |
| `load/two-instances.yml` | Compose override with a second limiter-service; the edge and Prometheus resolve the service name to both [REQ-MSR-05] |
| `scripts/load.sh` | Records rule set, instance count, share refused, overshoot, and the limiter's `allowed` increase next to k6's 200s |
| Latency over time | k6 writes native histograms, and every latency is taken over a short window. k6's ready-made p95 series covers the whole run so far, so in a ramp it would place the knee too late. The k6 dashboard asks the same way |
| Grafana overview | Panels per [REQ-MSR-06] |

Runs on the milestone train, in this order, the stack restarted between them:

| # | Run | Rules | Instances | Answers |
|---|---|---|---|---|
| 1 | load, no check | n/a | 0 | Baseline latency |
| 2 | load | roomy | 1 | Added latency |
| 3 | stress, then breakpoint | roomy | 1 | Knee, and what saturates |
| 4 | tight | tight | 1 | Overshoot expected: none |
| 5 | tight | tight | 2 | Overshoot expected: up to twice the limit |

## Trade-offs

**Considered:**

| Option | Gains | Costs | Ops impact (monitoring, debugging, rollback) | Why not |
|---|---|---|---|---|
| **Count per client in k6, for a small set of clients** | The number comes from outside the system under test | A separate script for correctness | One more entry type in the journal | — |
| Do nothing beyond the shortener's suite | No new scripts | No correctness result, which is half of the design | None | Misses the point of this repo |
| Trust the limiter's own counter | Least work | A limiter that counts wrongly would confirm itself | One metric | Kept as a cross-check only |
| Two instances in the v1 stack for good | No override file | v1 would ship knowingly wrong | Confusing for a visitor | The flaw is an experiment, not the product |

**Fit:** the measured half of stage v1 · verdict: must.

**Reversibility and future look:** two-way door. The same runs repeat in every later stage; `maxAllowed` gains a token-bucket
version in v3. The journal is append-only, so a wrong number is corrected by a note, never edited.

## Tests

- `node --test load/*.test.js`, a gate and a CI step. `maxAllowed`: one request, a run ending exactly at a window end, a run just past it.
- `K6_SCALE=0.1` harness check of every run in the table before the real ones.

## Rollout / rollback

Scripts and documents only; the released images do not change.

## Spec and doc impact

- `.specs/domains/releases/`: load suite and dashboards.
- `releases/README.md`, `docs/load/README.md`, `README.md`: results.
