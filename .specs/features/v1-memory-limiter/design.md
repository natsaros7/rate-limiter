# v1-memory-limiter Stage v1: one limiter, counts in memory — Design

Risk: medium. A mistake in the edge mapping switches limiting off without any error, and the client lookup is a trust
boundary, so `edge/nginx.conf` and `ClientResolver` are reviewed at the security-sensitive tier. Decided in
`docs/adr/0002-decision-service-behind-the-edge.md` and `docs/adr/0003-client-identity.md`.

- **Touches:** `services/limiter-service/` `edge/nginx.conf` `demo-api/nginx.conf` `releases/compose.template.yml`
  `scripts/smoke.sh` `docs/adr/` `pom.xml`

## Approach

### limiter-service ([REQ-MEM-01] [REQ-MEM-02] [REQ-MEM-03] [REQ-MEM-04] [REQ-MEM-05] [REQ-MEM-06] [REQ-MEM-11] [REQ-MEM-12] [REQ-MEM-13])

Base package `org.poc.ratelimiter.limiter`.

| Where | What |
|---|---|
| `domain/Rule` | Record: `id`, `path`, `plan` (null when the rule ignores plans), `limit`, `window`, `per` (`KEY_OR_IP` or `IP`). Validates itself [REQ-MEM-12] |
| `domain/ClientId` | Record over a string: `key:<api key>` or `ip:<address>`. Parses the address without a DNS lookup, maps IPv4-in-IPv6 to IPv4 and cuts IPv6 to /64 [REQ-MEM-05] |
| `domain/Decision` | Record: `allowed`, `available`, `resetAfter` |
| `domain/FixedWindow` | Pure function `(state or none, rule, now)` to `(new state, Decision)`. State is `count` and `endsAt`. No clock, no Spring [REQ-MEM-01] |
| `domain/RuleBook` | Finds the rule for a path and plan; checks the whole set at construction [REQ-MEM-03] [REQ-MEM-12] |
| `application/CheckService` | Implements `port/in/CheckQuota`: rule, then client, then store |
| `application/ClientResolver` | Known key gives key and plan, anything else gives the IP and the free plan. Known keys: `demo-` plus five digits from 00001 to `limiter.demo-key-count`; those numbered up to `limiter.pro-key-count` are `pro`. As shipped, `demo-00001` to `demo-01000` are pro and `demo-01001` to `demo-10000` are free [REQ-MEM-04] |
| `application/port/out/QuotaStore` | `Decision tryAcquire(Rule, ClientId)`. Throws `QuotaUnavailableException` when it cannot count |
| `adapter/out/memory/InMemoryQuotaStore` | `ConcurrentHashMap` keyed by rule id and client; `compute` makes read, decide and write one step per key. Time from an injected `InstantSource`. `@Scheduled` sweep every 10 s. When full: sweep once, then throw [REQ-MEM-02] [REQ-MEM-11] |
| `adapter/in/web/CheckController` | `GET /internal/check`, headers `X-Original-Path`, `X-Client-IP`, `X-Api-Key`. 204, 403, or 500 through the exception handler; a missing or invalid `X-Client-IP` is 400 [REQ-MEM-06] |
| `config/LimiterProperties` | `@ConfigurationProperties("limiter")`: rules, `demo-key-count` (`application.yml` sets 10000), `pro-key-count` (`application.yml` sets 1000), `max-counters` (default 100,000), `sweep-interval` (default 10 s). Startup fails, naming the field, when `demo-key-count` is outside 0 to 99999 or `pro-key-count` is outside 0 to `demo-key-count` [REQ-MEM-12]. `@EnableScheduling` sits in this package too: without it the sweep never runs [REQ-MEM-11] |
| Metrics | `limiter_decisions_total{rule,result}`, counted in the web adapter [REQ-MEM-13] |

Default rules (`application.yml`):

| Rule | Path | Counts per | Limit |
|---|---|---|---|
| `search-free` | `/api/search` | key, else IP | 100 per 60 s |
| `search-pro` | `/api/search` | key | 1,000 per 60 s |
| `login` | `/api/login` | IP | 10 per 60 s |

### edge and demo-api ([REQ-MEM-07] [REQ-MEM-08] [REQ-MEM-09] [REQ-MEM-10])

| Where | What |
|---|---|
| `edge/nginx.conf`, one block per route | `auth_request /_check;` then `auth_request_set` for the three headers, `error_page 403 = @limited`, `error_page 500 = @search_open` (search) or `= @login_closed` (login). `proxy_intercept_errors` stays off, so only the check's own 403 and 500 are mapped, not the API's |
| `/_check` | `internal`; no body sent; `proxy_set_header X-Client-IP $remote_addr`, `X-Original-Path` set to the matched route's path as a literal (`$uri` is decoded, so a `%0D%0A` in it could smuggle in a second check); connect and read timeout 100 ms; `proxy_next_upstream error` |
| `@limited` | `return 429` with the problem body; `Retry-After`, `RateLimit`, `RateLimit-Policy` from the check, all `always` |
| Upstreams | `keepalive 64` for limiter and demo-api, as in the shortener: without it the edge runs out of ports |
| `demo-api/nginx.conf` | `/api/search` and `/api/login` answer 200 with a small JSON body; `/status/<code>` answers 401, 403 or 500 for the smoke test, reached through an edge route with a check of its own path, which no rule covers; it closes when the check fails |
| `releases/compose.template.yml` | edge 2 CPU / 64 MiB, limiter-service 1 CPU / 512 MiB, demo-api 0.5 CPU / 32 MiB; no Postgres |

```mermaid
flowchart TD
    q["request on /api/search or /api/login"] --> c{"answer to the check"}
    c -->|204| api["forward to demo-api"]
    c -->|403| l["429 + Retry-After + problem body"]
    c -->|"500, 400, timeout, refused"| r{"route"}
    r -->|search| api
    r -->|login| u["503"]
```

## Trade-offs

**Considered:**

| Option | Gains | Costs | Ops impact (monitoring, debugging, rollback) | Why not |
|---|---|---|---|---|
| **`ConcurrentHashMap.compute`, window from the first request** | One atomic step per client, no locks of our own; same window meaning as v2's Redis version | A burst at the window edge gets twice the limit | One counter metric; a restart resets all counts | — |
| Do nothing | None | No baseline for v2 to improve on | None | The stage exists to be measured |
| Windows aligned to the clock (every full minute) | State is one number per client | All clients reset together and come back together | A spike each minute | v2 would then depend on clocks agreeing across instances |
| Caffeine cache for the counters | Expiry and a size cap for free | At the cap it evicts live counters, which hands out fresh limits without a sign | Over-admission nobody sees | The cap must fail loudly |
| At the cap, let new clients through uncounted | Search keeps working in the limiter itself | Login would be open too during a flood of addresses | Hidden in a metric | The route's setting at the edge already decides this |
| Limit by method and path | GET and POST can differ | `POST /api/search` would dodge the search limit | More rules to read | Path alone is safer |

**Fit:** stage v1 of the approved design · verdict: must.

**Reversibility and future look:** two-way door. `QuotaStore` is the seam: v2 adds a Redis adapter behind the same port and
v4 uses this one again as the local fallback. The fitness function is the ArchUnit rule that domain and application know no adapter.
Nothing is stored, so there is no data to migrate or lose beyond the current window.

## Tests

- **Unit:** `FixedWindow` at the exact end of a window, limit 1, time going backwards by a few milliseconds (count stays, window does not grow);
  jqwik over random arrival times.
- **Sweep:** an IT with a short sweep interval sees an ended window disappear without calling the sweep.
- **Concurrency:** 32 threads, 10,000 calls, limit 100, a fixed clock: exactly 100 allowed.
- **Trust boundary:** unknown, blank, very long and non-ASCII keys; a host name instead of an address must not cause a DNS lookup.
- **Stack (`scripts/smoke.sh`):** under the limit, over the limit, limiter stopped, API errors, forged header, double slash, closed paths.

## Rollout / rollback

First release of the repo, train v1. Rollback is stopping the stack; nothing persists.

## Spec and doc impact

- `.specs/domains/limiter-service/` and `.specs/domains/edge/`: created by the Specter setup, filled by the sync task.
- `README.md`: architecture diagram, the v1 row, how to run it.
