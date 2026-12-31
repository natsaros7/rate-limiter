# Pass-list: task 5, Check endpoint and metrics

Scope: `CheckService`, `CheckController`, exception mapping, headers, `limiter_decisions_total`, `MetricsIT`.
REQs: MEM-03, MEM-06, MEM-11, MEM-13. Gates: S1, G1.

1. [REQ-MEM-06] `GET /internal/check` answers 204 when the decision is allowed. The 204 carries both `RateLimit-Policy` and `RateLimit`, and has no `Retry-After`. A `CheckControllerTest` case asserts this.

2. [REQ-MEM-06] The same endpoint answers 403 when the limit is reached, with `RateLimit-Policy`, `RateLimit` and `Retry-After`. This is `CheckControllerTest#should_answer403_when_limitReached`.

3. [REQ-MEM-06] `Retry-After` is in whole seconds, rounded up, and never below 1. `CheckControllerTest#should_roundRetryAfterUp_when_refused` covers a fractional reset (for example 0.2 s gives 1, 1.01 s gives 2) and a zero or sub-second reset (gives 1).

4. [REQ-MEM-06] No code path in the controller or its exception handler returns status 429. A test asserts that every tested outcome (allowed, refused, no rule, store full, bad input) is not 429.

5. [REQ-MEM-03] `CheckService` picks the rule from `X-Original-Path` and the plan, using `RuleBook`, then the client from `ClientResolver`, then calls `QuotaStore.tryAcquire`. This is checked by a `CheckService` or controller test for `/api/search` (free and pro) and `/api/login`, whatever the HTTP method.

6. [REQ-MEM-03] When no rule matches the path, the check answers 204 with no `RateLimit-Policy`, `RateLimit` or `Retry-After` header, and the store is not called. This is `CheckControllerTest#should_allowWithoutHeaders_when_noRuleMatches`.

7. [REQ-MEM-11] When the store throws `QuotaUnavailableException` (full at 100,000 counters), the check answers 500 through the exception handler. This is `CheckControllerTest#should_answer500_when_storeFull`. The test uses a store stub or fake that throws the real exception type from the `QuotaStore` port.

8. [REQ-MEM-11] The 500 path does not answer 204, does not turn into 403 or 429, and does not let the request through uncounted inside the limiter. It leaves the route's setting to the edge.

9. [REQ-MEM-13] `limiter_decisions_total` is a counter registered in the web adapter (`adapter/in/web`), tagged `rule` and `result`. `result` takes only `allowed`, `refused`, `no_rule` and `error`. `MetricsIT` drives each of the four outcomes through the HTTP endpoint and asserts that the matching series increments by one.

10. [REQ-MEM-13] For `no_rule` the `rule` tag has a fixed placeholder value, not the request path. For `error` the tag carries the rule id if one was resolved, otherwise the same fixed placeholder. A test asserts that no tag value is built from a client IP, API key or raw path.

11. [REQ-MEM-13] A test asserts that the meter's tag keys are exactly `rule`, `result` and `application`. The test fails if a `client`, `ip`, `key` or `path` tag is added.

12. [REQ-MEM-13] Metric exposure: `MetricsIT` reads the counter from the running app (the actuator Prometheus endpoint or the `MeterRegistry`). The `application` tag comes from common-tag configuration, not from per-call code.

13. [Scope and design] A missing or invalid `X-Client-IP` answers 400, and the host-name case makes no DNS lookup. Only if this behaviour is added here, a test covers it. The check does not read `X-Api-Key` beyond handing it to `ClientResolver`.

14. [Layering, Gate G1] `CheckService` implements `port/in/CheckQuota`, and domain and application classes import nothing from `adapter`. The existing `ArchitectureTest` passes unchanged. `ArchitectureTest.java` is not in the diff.

15. [Scope] The diff touches only `services/limiter-service/` main and test code for this task. It does not touch `edge/`, `demo-api/`, `scripts/smoke.sh` or `releases/`. Gate S1 (spec lint) and G1 (build and all tests) are green at the head.
