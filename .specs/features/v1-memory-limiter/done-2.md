# Pass-list: task 2, Domain: rules, clients, fixed window

Scope: `Rule`, `RuleBook`, `ClientId`, `Decision`, `FixedWindow` and their tests, under `org.poc.ratelimiter.limiter.domain`. Gates: S1, G1. REQs: MEM-01, MEM-03, MEM-05, MEM-12.

1. [REQ-MEM-01] `FixedWindow` is a pure function `(state or none, rule, now)` → `(new state, Decision)`. State is `count` and `endsAt`. The domain package has no clock, no Spring and no adapter import. The task 1 `ArchitectureTest` passes in G1 without being edited.
2. [REQ-MEM-01] `FixedWindowTest#should_refuse_when_limitReached` exists. It shows that requests up to the limit are allowed and the next one is refused. It covers limit 1.
3. [REQ-MEM-01] `FixedWindowTest#should_startNewWindow_when_windowEnded` exists. It includes the exact instant `now == endsAt`, and the test asserts which side of the boundary that instant falls on. A request at or after the end starts a new window that begins at that request.
4. [REQ-MEM-01] `FixedWindowTest#should_keepWindowEnd_when_refused` exists. It asserts that `endsAt` is the same before and after a refusal and that `count` does not grow.
5. [REQ-MEM-01] A test covers `now` going backwards by a few milliseconds inside a window. The count stays correct and the window end does not grow.
6. [REQ-MEM-01] A jqwik property runs over random, ordered arrival times. For any sequence, the allowed requests in any one window never exceed the limit. The property uses generated limits and window lengths, not one fixed rule, and it fails if the refuse branch is removed.
7. [REQ-MEM-01] `Decision` is a record with `allowed`, `available` and `resetAfter`. Tests assert `available` and `resetAfter` for an allowed request, a refused request and the first request of a new window. `resetAfter` is the time left to `endsAt`, and `available` is never negative.
8. [REQ-MEM-03] `RuleBookTest` shows `/api/search` resolves to `search-free` for plan free and to `search-pro` for plan pro, and `/api/login` resolves to `login`. The lookup takes no HTTP method.
9. [REQ-MEM-03] `RuleBookTest` shows a path with no rule returns an empty result (for example `Optional.empty`), not an exception and not a default rule. It covers an unknown path, a prefix or longer path such as `/api/search/x`, and a different-case path.
10. [REQ-MEM-05] `ClientIdTest` covers IPv6. Two addresses in the same /64 give equal `ClientId`s, and addresses in different /64 blocks give different ones. It covers the boundary bit between the 64th and 65th bits. The same address written in short and long forms gives the same id.
11. [REQ-MEM-05] `ClientIdTest` covers IPv4 and IPv4-in-IPv6. `1.2.3.4` and `::ffff:1.2.3.4` give the same `ip:1.2.3.4` id. Two different IPv4 addresses are never merged.
12. [REQ-MEM-05] `ClientIdTest` shows that a host name or other non-literal input is rejected without a DNS lookup, and that the rejection is an exception type the later controller can map to 400. The test shows no lookup happens, for example by using an unresolvable name and asserting the rejection.
13. [REQ-MEM-05] `ClientId` supports both `key:<api key>` and `ip:<address>` forms. A test shows a key id and an IP id with the same text are not equal.
14. [REQ-MEM-12] `RuleBookTest` shows that construction fails when a rule has a non-positive limit. This case is covered by `Rule`, `RuleBook` or both. The exception message names the broken field (`limit`).
15. [REQ-MEM-12] `RuleBookTest` shows a zero or negative window is rejected, and a window that is not a whole number of seconds (for example 1500 ms) is rejected. Each message names `window`.
16. [REQ-MEM-12] `RuleBookTest` shows duplicate rule ids are rejected. The message names `id` and the duplicate value.
17. [REQ-MEM-12] `RuleBookTest` shows a path that has plan-specific rules but is missing a rule for one plan it can meet is rejected. For example, `/api/search` with only `search-pro` fails. The message names the path and the missing plan.
18. [REQ-MEM-12] `RuleBookTest` shows the default rule set is accepted: `search-free` and `search-pro` on `/api/search` (100/60 s and 1,000/60 s), and `login` on `/api/login` with no plan (10/60 s) and `per` IP.
19. [REQ-MEM-12] The task adds no `LimiterProperties`, `ClientResolver`, store, controller or `application.yml` code. Only the domain-level `RuleBookTest` is used for MEM-12 here, because `LimiterPropertiesTest` belongs to task 4.
20. [All] The change touches only `services/limiter-service/` domain sources and tests, plus the `pom.xml` entry for jqwik if the skeleton lacks it. It has no edits to `.specs/kit`, `ArchitectureTest`, `edge/`, `scripts/smoke.sh` or compose files. Gates S1 and G1 are green at the head.
