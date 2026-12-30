# Pass-list: task 3, In-memory store

Scope: `QuotaStore` port, `InMemoryQuotaStore` with sweep and cap, and the many-threads test. REQ-MEM-02 and REQ-MEM-11. Base package `org.poc.ratelimiter.limiter`.

1. [REQ-MEM-02] `application/port/out/QuotaStore` exists with `Decision tryAcquire(Rule, ClientId)`. It declares or documents that it throws `QuotaUnavailableException` when it cannot count. The exception class is in the diff.
2. [REQ-MEM-02] `adapter/out/memory/InMemoryQuotaStore` implements `QuotaStore`. It keeps counters in a `ConcurrentHashMap` keyed by rule id and client. Read, decide and write happen inside one `compute` call per key, with no separate get-then-put.
3. [REQ-MEM-02] The store reuses the existing pure `FixedWindow` function for the decision. It does not reimplement window logic. Time comes from an injected `InstantSource`, never from `Instant.now()` or `System.currentTimeMillis()`.
4. [REQ-MEM-02] `InMemoryQuotaStoreTest#should_allowExactlyLimit_when_calledFromManyThreads` exists. It uses 32 threads and 10,000 calls on one client and one rule with limit 100, under a fixed clock. It asserts that exactly 100 calls were allowed. The threads start together (latch or barrier), and the test waits for all of them before asserting.
5. [REQ-MEM-02] The test in check 4 would fail if the `compute` were replaced with a non-atomic get-then-put. The test is not a single-threaded loop.
6. [REQ-MEM-11] The store has a sweep method that removes every counter whose window has ended, judged by the injected clock. It leaves counters whose window is still open. It is annotated `@Scheduled`, and the interval is read from `limiter.sweep-interval` with a default of 10 s. The diff does not add `@EnableScheduling`, which is task 4.
7. [REQ-MEM-11] `InMemoryQuotaStoreTest#should_dropEndedWindows_when_swept` exists. It advances a controllable clock past a window end and calls the sweep. It asserts that the ended counter is gone (by size or by a fresh window on the next call) and that a live counter is kept.
8. [REQ-MEM-11] The store keeps at most 100,000 counters. The cap is a constructor parameter or a configuration value with 100,000 as the default, so the test can use a small cap.
9. [REQ-MEM-11] When a new client arrives at the cap, the store sweeps once and retries. If it is still full, it throws `QuotaUnavailableException`. It does not evict live counters and does not let the client through uncounted.
10. [REQ-MEM-11] `InMemoryQuotaStoreTest#should_fail_when_full` exists. It fills the store to a small cap with live windows, then asserts that a new client gets `QuotaUnavailableException`.
11. [REQ-MEM-11] A test (in `should_fail_when_full` or beside it) shows that existing clients at the cap still get decisions. It also shows that a new client succeeds once a sweep has freed room, which covers the "sweep once, then throw" step.
12. [REQ-MEM-11] The cap check cannot be overshot by concurrent new clients. The size check and the insert are not a racy check-then-act, or the diff shows the bound still holds. If it does not hold, the diff documents the slack.
13. [REQ-MEM-02, REQ-MEM-11] Layering holds, and the existing `ArchitectureTest` passes (gate G1) without edits to that file. The port is in `application/port/out`. `InMemoryQuotaStore` is in `adapter/out/memory`. Domain and application classes import nothing from `adapter`.
14. Scope: the diff adds no `ClientResolver`, `LimiterProperties`, `CheckService`, `CheckController`, metrics or `application.yml` rules. It makes no edits to `edge/`, `demo-api/`, `scripts/smoke.sh` or the kit, and none to the task 2 domain classes beyond what the port needs. `CounterSweepIT` is not added here.
15. Gates: S1 (spec lint) and G1 (build and tests) exit 0 at the head.
