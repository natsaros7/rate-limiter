# Rate limiter POC: design

Date: 2026-12-30 · Status: approved 2026-12-30 · Owner: Nikos Atsaros

## 1. Intent

A public system-design POC in the same series as [url-shortener](https://github.com/natsaros7/url-shortener): take a classic
interview problem, build it simply, grow it in measured stages. The same three jobs, all equal:

- **Showcase:** a growth story backed by numbers.
- **Learn:** see how a limiter goes wrong (wrong counts, a dead Redis, one hot client), instead of reciting it.
- **Practice:** every stage answers "what breaks first, and what do you add?".

What differs from the shortener: there, stages were driven by speed. A limiter can be fast and still wrong, so every stage
here is measured on **two axes: cost** (latency, CPU) **and correctness** (how many requests got through compared with the limit).

## 2. Goals, non-goals, anti-goals

**Goals**
- Limit requests per client and per rule. Over the limit, the caller gets 429 with a usable `Retry-After`.
- The limit holds across several instances, not per instance.
- The check is cheap: target p95 added by the limiter < 5 ms on a laptop, whole request p95 < 50 ms.
- A failing limiter does what each rule says it should do, and never hangs the request.
- Each stage is a release train with load and correctness results next to it.
- Code as in the shortener: hexagonal, TDD, ArchUnit, Testcontainers.

**Non-goals**
- Real accounts, authentication, billing quotas, an admin UI, changing rules without a restart.
- Several rules on one request (burst plus daily). One request matches one rule; more is argued on paper (§6).
- DDoS protection. A flood is stopped before the application; this protects fair use and capacity.
- Concurrency limiting and load shedding by system state (named in the README as neighbours of this problem).
- Kubernetes. Local runtime is docker compose only.

**Anti-goals** (failure even if it works)
- A wrapper around a rate-limiting library, which hides the part worth learning.
- Latency numbers with no statement of how many requests were wrongly let through.
- Numbers that were not measured, or a bottleneck that was staged without saying so.
- Any client-specific name, host, package root or ticket from work.

## 3. Constraints

- Public repo `natsaros7/rate-limiter`; local path `~/Developer/projects/pocs/rate-limiter`.
- Java 25, Spring Boot 4.2.x, Maven wrapper. Redis 8.8 or later from v2 (for `INCREX`, §6).
- The skeleton (parent pom, CI, release-please, trains, observability, k6, gates) is copied from the series skeleton, minus
  Postgres, Flyway and postgres-exporter: nothing here needs a relational database.
- Load runs use the `factory` Colima VM (10 CPU / 18 GiB), one at a time, with nothing else running.
- Conventional Commits with scope: `limiter-service`, `edge`, `releases`, `build`.

## 4. Approaches considered: where the limiter sits

| Approach | Pros | Cons | Ops impact | Verdict |
|---|---|---|---|---|
| Filter inside each application | No extra hop | Every service carries the code and the Redis client; not reusable across languages | A limiter fix means redeploying every service | Rejected |
| Java gateway that proxies and limits | One process, one hop less | The load test would mostly measure a hand-written proxy | Gateway down means everything is down | Rejected |
| **Decision service behind the edge: nginx asks it "may this pass?" (`auth_request`) and enforces the answer** | The limiter is small and measured alone; nginx does the proxying; the API behind it does not know the limiter exists; the same shape as Envoy's external rate limit service | One extra network hop per request; nginx needs careful error mapping (§5.3) | The limiter scales, restarts and rolls back on its own; the edge decides what happens when it is gone | **Recommended** |
| nginx's own `limit_req` | Almost no work | Counts per nginx instance, no shared state, no per-client plan | Config only | Rejected: nothing left to learn |

## 5. Architecture

### 5.1 Components (final shape, v5)

```mermaid
flowchart LR
    client([client]) -->|":8083"| edge["edge (nginx)<br/>asks, then enforces"]
    edge -->|"1. may this pass?"| l1["limiter-service #1"]
    edge -.->|"round robin"| l2["limiter-service #2"]
    edge -->|"2. yes: forward"| api["demo-api<br/>(nginx, fixed answer)"]
    edge -->|"2. no: 429 + Retry-After"| client
    subgraph shards["Redis Cluster (one Redis in v2 to v4)"]
        r1[("shard 1")]
        r2[("shard 2")]
        r3[("shard 3")]
    end
    l1 --> shards
    l2 --> shards
```

| Component | Owns | From |
|---|---|---|
| `edge` | nginx config: identity headers, the check, 429 and failure answers, routing. `/internal/*` and `/actuator/*` are closed | v1 |
| `limiter-service` | Rules, client lookup, algorithms, the decision. One instance in v1, two from v2 | v1 |
| `demo-api` | Nothing. An nginx container with a fixed answer, so the limiter's cost is what shows | v1 |
| Redis | Counters only, no persistence. One in v2 to v4, three cluster primaries in v5 | v2 |

### 5.2 One request

```mermaid
sequenceDiagram
    participant C as client
    participant E as edge
    participant L as limiter-service
    participant R as Redis
    participant A as demo-api
    C->>E: GET /api/search (X-Api-Key)
    E->>L: GET /internal/check (method, path, client IP, API key)
    L->>L: find rule, resolve client
    L->>R: one round trip: count and decide
    R-->>L: allowed?, left, wait time
    alt allowed
        L-->>E: 204 + RateLimit headers
        E->>A: GET /api/search
        A-->>E: 200
        E-->>C: 200 + RateLimit headers
    else over the limit
        L-->>E: 403 + RateLimit headers + Retry-After
        E-->>C: 429 + the same headers
    end
```

### 5.3 Contract between edge and limiter

| Limiter answers | Edge does | Client sees |
|---|---|---|
| 204 | Forwards the request | The API's own answer, plus `RateLimit` headers |
| 403 | Stops | 429, `Retry-After`, problem body |
| 401 | Stops | 503: the limiter is up but cannot count, and this rule says refuse |
| 5xx, timeout, connection refused | The limiter itself is gone: follows the route's setting at the edge | `/api/search`: the request passes. `/api/login`: 503 |

The limiter says 403 and the edge turns it into 429 (and 401 into 503), because nginx's `auth_request` accepts only 2xx, 401 and 403; **any
other status, including 429, counts as an error**. Combined with "let requests pass on error", a limiter that answered 429
would silently limit nobody. This was tried on nginx 1.31.11 before writing this: the 429 case did let the request through,
the 403 mapping gave the client a correct 429 with headers, the 401 mapping gave a 503, POST bodies survived, a dead or hanging limiter followed the
failure path, and the API's own 401, 403 and 500 answers passed through unchanged. The smoke test keeps a check for it.

nginx by default sends a timed-out check again to the other instance, which could count one request twice. That is set to retry on
connection errors only. A connection that breaks after the limiter counted can still count twice; that small risk is accepted.

### 5.4 Public API

| Method | Path | Rule | Result |
|---|---|---|---|
| GET | `/api/search` | Per client; the plan (`free`, `pro`) sets the limit | 200, or 429 |
| POST | `/api/login` | Per IP address, strict and low | 200, 429, or 503 when the limiter cannot decide |

Headers follow the IETF draft `draft-ietf-httpapi-ratelimit-headers-12` (November 2026, still a draft, so the README says which version):

```
RateLimit-Policy: "search-free";q=100;w=60
RateLimit: "search-free";a=0;w=12
Retry-After: 12
```

`q` is the quota, `a` what is still available, `w` seconds. The 429 body is `application/problem+json` with the draft's
`quota-exceeded` type and `violated-policies`.

### 5.5 Domain (limiter-service)

- `Rule`: id, route match, limit, window, burst, algorithm, failure setting. `ClientId`: the resolved client. `Decision`: allowed, available, retry after.
- An algorithm is a pure function: (state, rule, now) gives (new state, decision). No Spring, no Redis, no clock inside.
- Out-port `QuotaStore.tryAcquire(rule, client)` returns a `Decision`. Adapters: `adapter/out/memory` (v1), `adapter/out/redis` (v2).
- Rules are `@ConfigurationProperties` records, validated at startup: a bad rule stops the service.

**Who is the client?** The edge always overwrites `X-Client-IP` with the real peer address and never trusts `X-Forwarded-For`
from outside. An API key counts as an identity only if it is known; an unknown or missing key falls back to the IP. Without
that, a caller could send a new random key each time and never be limited. Known keys are a configured demo range
(`demo-00001` to `demo-10000`), enough for load tests without a user database. IPv6 addresses count per /64 block. Counters in
memory expire and are capped, so many clients cannot fill the heap.

## 6. Stages (release trains)

```mermaid
flowchart TB
    v1["v1 one instance<br/>counts in memory"] -->|"two instances = twice the limit"| v2["v2 shared Redis<br/>one atomic call"]
    v2 -->|"a burst at the window edge = twice the limit"| v3["v3 four algorithms<br/>compared, one chosen"]
    v3 -->|"Redis stops, now what?"| v4["v4 failure rules<br/>timeout, breaker, local limit"]
    v4 -->|"one client fills one shard"| v5["v5 hot keys<br/>shards, local denial, leases"]
```

| Train | Stage | Built | Measured | Interview point |
|---|---|---|---|---|
| v1 | One instance, in memory | Edge check, rules, client lookup, headers, fixed window in memory | Latency added by the check (same load with and without it); knee; then the same limit with **two** instances: how many got through | Where a limiter sits; why local counters stop working at the second instance |
| v2 | Shared Redis | Two instances, fixed window in one Redis with `INCREX` | Requests let through with two instances against the limit (expected: exact); latency and Redis CPU per decision | Atomicity: why read-then-write lets extra requests through; what the network hop costs |
| v3 | Algorithms | Fixed window, sliding log, sliding counter and token bucket, chosen per rule. The default is picked from the results | Same recorded traffic through all four: extra and missing requests against the exact answer, largest burst let through, Redis CPU per decision, bytes per client | Accuracy against memory against cost; what "100 per minute" really promises |
| v4 | Redis failure | 20 ms budget per call, circuit breaker, a failure setting per rule: pass, refuse, or a local limit of `limit / instances` | Redis stopped, frozen and restarted under load: p95 through the outage, requests over the limit, time to recover | Fail open or closed is a business choice per route, not one global switch |
| v5 | Hot keys | Three Redis shards. Then two fixes in the limiter: remember a denial locally until its retry time; lease tokens in small batches | CPU per shard with even traffic and with one hot client; Redis calls per decision; accuracy with leases | Sharding fixes a busy Redis, not a busy key |
| Paper | Beyond one machine | README section and diagram: several regions, several rules at once, trying a rule without enforcing it, rule changes at run time | n/a | The "and at 100x?" follow-up |

### v2: one atomic step, and who owns the clock

Redis 8.8 (May 2026) added `INCREX`, which increments, checks an upper bound and sets the expiry in one atomic step. Its
documentation shows this exact use:

```
INCREX rl:{search-free:demo-00042} BYINT 1 UBOUND 100 EX 60 ENX
```

It returns the new value and what was actually added; 0 added means "over the limit". It does not return the time left, so a
`PTTL` goes in the same round trip to fill `Retry-After` and `w`. The two are not atomic together, and need not be: `INCREX` alone
decides, `PTTL` only informs. The classic answer (a Lua script, or
`INCR` followed by `EXPIRE`, which leaves a counter that never expires if the process dies in between) becomes the comparison
in the ADR. The window starts with a client's first request and Redis owns the expiry, so clock differences between the two
instances do not matter. A test also runs the naive read-then-write version from many threads, to show it letting extra requests through.

If `INCREX` does not behave as documented in the pinned image, the same step is a short Lua script. That is checked first in v2.

### v3: what is compared

| Algorithm | State per client | Known weakness |
|---|---|---|
| Fixed window | One counter | Up to twice the limit around a window edge |
| Sliding log | One entry per allowed request | Exact, but memory grows with the limit |
| Sliding counter | Two counters | An estimate: assumes the previous window was evenly spread, so the worst case is just under twice the limit. Cloudflare reported 0.003% wrong decisions over 400 million requests |
| Token bucket (stored as one timestamp, the GCRA form) | One number | Lets a configured burst through by design, so "100 per minute" can be 100 plus the burst |

- **Stated bounds**, for any stretch of time as long as the window: fixed window and sliding counter at most twice the limit, sliding log
  exactly the limit, token bucket the limit plus the burst.
- **Correctness** comes from replaying recorded traffic with a controlled clock: steady at the limit, a burst at the window
  edge, and on/off bursts. The sliding log is the exact answer the others are compared with. For the token bucket the
  difference is a design property, not an error, and the README says so.
- **The same decisions in Java and in Redis:** the sliding log, sliding counter and token bucket scripts take the time as an
  optional argument (tests pass it, production uses Redis `TIME`). A property test feeds random traffic to both versions and
  requires identical answers. The fixed window relies on Redis expiry, so its Redis version has its own tests with short windows.
- The sliding log runs with the `tight` rules only, since its memory grows with the limit. Bytes per client are measured for all four.
- **Expected winner: token bucket**, for one number per client and an exact retry time. The measurements decide, and the ADR is written after them.

### v4: when Redis fails

```mermaid
stateDiagram-v2
    [*] --> Shared
    Shared --> Degraded: errors or timeouts pass the threshold
    Degraded --> Probing: after a pause
    Probing --> Shared: test calls succeed
    Probing --> Degraded: a test call fails
    note right of Shared: Redis decides, 20 ms budget per call
    note right of Degraded: no Redis calls, each rule's failure setting decides
```

| Setting | During an outage | Used for |
|---|---|---|
| Local limit | Each instance counts alone at `limit / instances` | `/api/search` |
| Refuse | 503 | `/api/login`: guessing passwords must not become free |
| Pass | No limit | Available, not used by the demo routes |

Without the breaker, every request during a freeze would wait the full 20 ms. Redis runs with `noeviction`: a full Redis must raise an error, not quietly drop counters and hand out fresh limits.
Counters are not persisted: after a restart every client
starts fresh, so the worst case is one extra full limit per client per restart. That is accepted and written down.
If the limiter itself is gone, the edge applies pass or refuse per route (§5.3).

### v5: one hot client

```mermaid
sequenceDiagram
    participant L as limiter-service
    participant S as the client's shard
    Note over L: hot client, well under its limit
    L->>S: take 20 tokens
    S-->>L: granted 20, valid for 1 s
    L->>L: 20 decisions, no Redis call
    Note over L: hot client, over its limit
    L->>S: take 1 token
    S-->>L: granted 0, next token in 3 s
    L->>L: deny locally for 3 s, no Redis call
```

- Leases and exact retry times need tokens, so the hot rule in v5 uses the token bucket whatever v3 picks as the default.
- Measured in order, one change at a time: one Redis, three shards, plus local denial, plus leases.
- **Local denial** is exact when the retry time is the wait for one token, never for a whole lease: nobody can get a token before it. It covers the usual hot client, one far over its limit.
- **Leases** trade accuracy for fewer calls. Tokens are deducted when leased, so the total never exceeds what the bucket gave
  out. An instance holds at most one live lease per client. Leased tokens may be spent up to 1 s late, so a window can hold at most `instances × lease size` more than the bucket's
  own bound. Unused ones are lost, so a client can get slightly less. The lease shrinks to 1 near the limit. The README gives the measured difference.
- **The bottleneck is staged, and says so.** A Redis with one full CPU did about 157,000 token-bucket decisions per second in a
  quick local try, far above what this laptop can send through the edge. So all v5 runs, before and after, give each shard 0.1 CPU
  (about 4,000 to 5,000 decisions per second in the same try). That shows the shape of the problem, not Redis's capacity.
- **The breaker from v4 is per shard**, so a hot shard does not push every client into the fallback. The CPU quota uses a 10 ms period,
  because the default 100 ms period pauses Redis for about 90 ms at a time, far past the 20 ms budget. Each run reports how many
  decisions came from the fallback; the first ones mark the shard's knee.

## 7. Load and correctness tests

- Same k6 suite, validity rules and journal as the shortener: `load`, `stress`, `breakpoint` (until p95 > 50 ms or 100 failed
  requests, the series' rule), `spike`, `soak` (milestones only). 200 and 429 are both expected answers and are reported apart.
- 10,000 clients with skewed popularity. Two rule sets: `roomy` (almost nobody is limited, for latency and the knee) and `tight` (many are, for correctness).
- **Correctness under load:** with the `tight` rules, clients send well over their limit for a run of length D. Let through per client is
  compared with the most the rule allows over D: `limit × windows started` for the fixed window, `burst + limit × D / window` for the
  token bucket. k6 counts the 200s, the limiter counts its own allowed decisions, and the two must agree. Bounds over any
  stretch of time are checked in the replay and property tests, where the clock is controlled.
- Per-IP rules stay out of the load runs: all k6 traffic comes from one address, and the edge has no header that could fake another. Integration tests and the smoke test cover them.
- One extra k6 profile in v5: 50% of traffic from one client.
- Every stage records **what broke first and why**. For a limiter that can be the count, not a resource.
- Every request now crosses the edge twice, so the edge may saturate first. It gets 2 CPUs from the start. If it is still the
  first limit, that is the finding.

| Container | CPU | Memory |
|---|---|---|
| edge | 2.0 | 64 MiB |
| limiter-service, each | 1.0 | 512 MiB |
| demo-api | 0.5 | 32 MiB |
| Redis, v2 to v4 | 1.0 | 128 MiB |
| Redis shards, v5, each | 0.1 (v5 runs only) | 64 MiB |

The stack is 1,248 MiB in v2 to v4 and 1,312 MiB in v5, about 2.3 GiB with observability; k6 is extra, as in the shortener. Limits stay the same in v1 to v4 so stages compare.

## 8. Repository layout and releases

```
rate-limiter/
  README.md  CLAUDE.md  pom.xml
  services/limiter-service/   src/main/java/org/poc/ratelimiter/limiter/
                                domain/ application/ adapter/in/web/ adapter/out/{memory,redis}/ config/
  edge/nginx.conf             demo-api/nginx.conf
  releases/                   compose.template.yml, one folder per train, README.md with results
  load/  observability/  scripts/
  docs/adr/  docs/load/  docs/superpowers/
```

Versioning, trains, images (`ghcr.io/natsaros7/rate-limiter-limiter-service:<semver>`) are the shortener's
(its design spec §8). The release steps are run by a script, not by workflows (ADR 0004). There are no events, so there is no `contracts` module. An old stage runs from its
own train folder. The four algorithms are not such a switch: `algorithm` is a normal setting of a rule.

## 9. Decisions to record as ADRs

| ADR | Decision | Stage |
|---|---|---|
| 0001 | Monorepo with release trains (from the skeleton) | v1 |
| 0002 | A decision service behind the edge, and how its answers map to 429, pass and refuse | v1 |
| 0003 | Who the client is, and which headers are trusted | v1 |
| 0004 | A script runs the release steps (from the skeleton) | v1 |
| 0005 | `INCREX` decides in one atomic step, Redis owns the clock; Lua and `INCR` + `EXPIRE` rejected | v2 |
| 0006 | The default algorithm, from the measured comparison | v3 |
| 0007 | Failure setting per rule, time budget and breaker | v4 |
| 0008 | Shards, local denial and leases, with the accepted inaccuracy | v5 |

## 10. Quality gates and operations

- TDD, `should_doX_when_Y`, `*Test` and `*IT`, real Redis through Testcontainers, 85% line coverage floor, ArchUnit as in the shortener (plus: domain and application know no Redis type).
- jqwik property tests: no algorithm passes its stated bound for any traffic; Java and Redis versions agree.
- Gates: G1 build and tests; G3 stack smoke, including "over the limit gives 429" and "limiter stopped: search passes, login gives 503"; G4 observability. G2 (contracts) does not exist here.
- Metrics: decisions by rule and result, check latency, Redis errors, breaker state, leases. Never a label per client: 10,000 clients would be 10,000 series.
- Logs to stdout, graceful shutdown, liveness is a ping. **Redis is not part of readiness:** otherwise a Redis outage would take out the instances that are meant to handle it.
- Compose ports on `127.0.0.1`; Redis publishes no port.
- From v1 on, each stage is a Specter story built by the factory (0.18.0), with a $10 limit per story. A stage can be more than one story: my
  estimate is 8 in all (v3 and v5 two each, v1 two, v2 and v4 one), so at most $80 if every story used its whole limit. Load runs are done by hand on the Mac.

## 11. Calls confirmed with the design

1. The limiter is a separate decision service behind nginx, not a filter or a Java gateway (§4).
2. Fixed window first, because its two flaws (the second instance, the window edge) are what v2 and v3 fix.
3. All algorithms are written by hand, with no Bucket4j or similar: the algorithm is the lesson.
4. Redis 8.8's new `INCREX` instead of the classic Lua script for the fixed window.
5. Login refuses and search falls back to a local limit when Redis is down.
6. v5 deliberately starves Redis of CPU to make a hot key visible, and says so next to the numbers.

## 12. Left to the builder

- Exact limits of the two rule sets, k6 rates and the recorded traffic files.
- Breaker library or a small hand-written one (decided in ADR 0007), thresholds, and pause length.
- Lease size and how it shrinks; 20 tokens and 1 s are starting points.
- Eviction of in-memory counters, and the Redis Cluster setup script for compose.

## Sources

- Redis: [`INCREX`](https://redis.io/docs/latest/commands/increx/), [8.8 release notes](https://redis.io/docs/latest/operate/oss_and_stack/stack-with-enterprise/release-notes/redisce/redisos-8.8-release-notes/)
- IETF: [RateLimit header fields, draft 12](https://datatracker.ietf.org/doc/html/draft-ietf-httpapi-ratelimit-headers-12)
- nginx: [`auth_request`](https://nginx.org/docs/http/ngx_http_auth_request_module.html)
- Cloudflare: [counting things](https://blog.cloudflare.com/counting-things-a-lot-of-different-things/) (sliding counter and its error figures)
- Stripe: [rate limiters](https://stripe.com/blog/rate-limiters) (fail open, trying a limiter without enforcing it)
- GitHub: [sharded, replicated limiter](https://github.blog/engineering/infrastructure/how-we-scaled-github-api-sharded-replicated-rate-limiter-redis/)
- Envoy: [global rate limiting](https://www.envoyproxy.io/docs/envoy/latest/intro/arch_overview/other_features/global_rate_limiting)
