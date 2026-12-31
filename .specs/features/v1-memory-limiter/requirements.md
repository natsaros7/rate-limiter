# v1-memory-limiter Stage v1: one limiter, counts in memory — Requirements

Status: In progress (approved 2026-12-30)

Tracker: none. Branch `orch/v1-memory-limiter/integration`. Size M.

## Why

Verified on main 2026-12-30 (`9e56e4c`): the repo holds a README and a license, and no code. The approved design is
`docs/superpowers/specs/2026-12-30-rate-limiter-design.md` (PR #1).

- Stage v1 is the smallest thing that limits: nginx asks one limiter-service, which counts in its own memory (design §5, §6).
- Its two flaws are wanted, because later stages fix them: a second instance doubles the limit (v2), and a burst at the
  window edge gets twice the limit through (v3).
- nginx's `auth_request` accepts only 2xx, 401 and 403. A limiter that answered 429 would count as an error, and a route
  that passes on error would then limit nobody (tried on nginx 1.31.11, design §5.3).
- Load measurement and dashboards are the next story, `v1-measure`. This one ends with a stack that limits correctly.

## User story

As an API owner, I want each client held to its limit before a request reaches my API, so that one client cannot use up
capacity meant for everyone.

## Requirements

| ID | Requirement | Acceptance |
|---|---|---|
| [REQ-MEM-01] | **A client gets at most its limit per window.** The window starts at the client's first request and lasts the rule's length. Requests up to the limit pass, later ones are refused until the window ends, and a refused request does not extend it | `FixedWindowTest#should_refuse_when_limitReached`, `#should_startNewWindow_when_windowEnded`, `#should_keepWindowEnd_when_refused`; jqwik property: for any arrival times, no window lets more than the limit through |
| [REQ-MEM-02] | **Concurrent requests never exceed the limit.** With many threads on one client in one window, exactly the limit passes | `InMemoryQuotaStoreTest#should_allowExactlyLimit_when_calledFromManyThreads` |
| [REQ-MEM-03] | **The rule comes from the path and the plan.** `/api/search` uses `search-free` or `search-pro`, `/api/login` uses `login`, whatever the HTTP method. A path without a rule passes, without `RateLimit` headers, and is counted as `no_rule` | `RuleBookTest`; `CheckControllerTest#should_allowWithoutHeaders_when_noRuleMatches` |
| [REQ-MEM-04] | **Only a known API key is an identity.** On `/api/search`, a known key counts per key under its plan. A missing or unknown key counts per IP address under the free plan. `/api/login` always counts per IP address | `ClientResolverTest#should_useIp_when_keyUnknown`, `#should_useKey_when_keyKnown`, `#should_ignoreKey_when_ruleIsPerIp`; the last pro key and the first free key each get their plan |
| [REQ-MEM-05] | **IPv6 clients count per /64 block.** Two addresses in one /64 share a counter; IPv4 counts per address, including IPv4 written as IPv6 | `ClientIdTest` with both forms |
| [REQ-MEM-06] | **Check answers 204 or 403 with the limit headers.** `GET /internal/check` answers 204 when allowed and 403 when refused, both with `RateLimit-Policy` and `RateLimit`; 403 also has `Retry-After`, in whole seconds, rounded up, at least 1. It never answers 429 | `CheckControllerTest#should_answer403_when_limitReached`, `#should_roundRetryAfterUp_when_refused` |
| [REQ-MEM-07] | **The client sees 429 with a problem body.** The edge turns 403 from the check into 429, keeps the three headers, and sends `application/problem+json` of type `quota-exceeded` naming the rule in `violated-policies` | `scripts/smoke.sh`: one request over the login limit |
| [REQ-MEM-08] | **A missing limiter does not hang requests.** When limiter-service is stopped or does not answer within 100 ms, `/api/search` passes and `/api/login` answers 503 | `scripts/smoke.sh` stops the limiter and checks both |
| [REQ-MEM-09] | **The API's own errors pass through.** A 401, 403 or 500 from demo-api reaches the client unchanged, never as 429 or 503 | `scripts/smoke.sh`, using demo-api's `/status/<code>` test path through the edge |
| [REQ-MEM-10] | **Clients cannot choose their identity or reach the check.** The edge overwrites `X-Client-IP`, sends the normalised path, and answers 404 for `/internal/*` and `/actuator/*` | `scripts/smoke.sh`: a forged `X-Client-IP` and `/api//search` hit the same counter; a line break encoded in the path smuggles in no second check; `/internal/check` answers 404 |
| [REQ-MEM-11] | **Counters cannot fill the heap.** Ended windows are removed every 10 s. At most 100,000 counters are kept; a new client beyond that makes the check answer 500, so the edge applies the route's setting | `InMemoryQuotaStoreTest#should_dropEndedWindows_when_swept`, `#should_fail_when_full`; `CounterSweepIT#should_dropEndedWindow_when_onlyTheScheduleRuns`; `CheckControllerTest#should_answer500_when_storeFull` |
| [REQ-MEM-12] | **A bad rule or key count stops the service at startup.** Limit and window must be positive, the window a whole number of seconds, rule ids unique, and every path must have a rule for each plan it can meet. There can be no more pro keys than demo keys | `RuleBookTest`, `LimiterPropertiesTest`, each naming the broken field in the message |
| [REQ-MEM-13] | **Decisions are counted per rule, never per client.** `limiter_decisions_total{rule,result}` with result `allowed`, `refused`, `no_rule` or `error` | `MetricsIT`; a test asserts the only labels are `rule`, `result` and `application` |

## Out of scope

- Redis, a second instance in the stack, other algorithms, failure settings per rule inside the limiter (v2 to v4).
- The 401 answer for "refuse, cannot count" (design §5.3): nothing sends it before v4, so the edge mapping comes with it.
- Load runs, k6 scripts, dashboards and the two-instance experiment: story `v1-measure`.
- Changing rules without a restart; real API keys.

## Open decisions

- None. The calls made here beyond the design are in `design.md` under Trade-offs.
