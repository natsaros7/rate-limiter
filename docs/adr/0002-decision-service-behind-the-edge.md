# 0002. A decision service behind the edge, asked through auth_request

- Status: Accepted
- Date: 2026-12-30

## Context

Every request must be checked before it reaches the API. The check has to be usable by any API behind the edge, measurable
on its own, and replaceable stage by stage. nginx already fronts the system, so URLs do not change between stages.

nginx's `auth_request` module sends a subrequest first and reads only its status: 2xx passes, 401 and 403 refuse, anything
else is an error. The approved design is `docs/superpowers/specs/2026-12-30-rate-limiter-design.md` (sections 4 and 5.3).

## Options

### Where the limiter sits

| Option | Why it lost or won |
|---|---|
| Filter inside each application | No extra hop, but every service carries the code and later the Redis client, and a limiter fix redeploys them all. Rejected. |
| Java gateway that proxies and limits | One process, but the load test would mostly measure a hand-written proxy, and a gateway failure takes everything down. Rejected. |
| nginx `limit_req` | Counts per nginx instance, no shared state, no per-client plan. Nothing left to learn. Rejected. |
| Separate decision service, asked by nginx | The limiter is small and measured alone, and it scales and rolls back alone. Costs one network hop per request. Chosen. |

### How "over the limit" is signalled to nginx

| Option | Why it lost or won |
|---|---|
| The limiter answers 429 | nginx treats it as an error. On a route that passes on error the request goes through, so nothing is limited and nothing looks broken. Tried on nginx 1.31.11. Rejected. |
| The limiter answers 403, the edge turns it into 429 | 403 is a refusal nginx understands, and response headers survive the mapping. Tried on the same version. Chosen. |

## Decision

- nginx asks `GET /internal/check` on limiter-service for every limited route. The path is closed from outside.
- 204 passes the request on. 403 becomes 429 with `Retry-After`, `RateLimit`, `RateLimit-Policy` and a problem body.
- Any error, or no answer within 100 ms, follows a setting on the route: `/api/search` passes, `/api/login` answers 503.
- 401 is reserved for "the limiter runs but cannot count, and this rule refuses". It arrives with the failure stage (v4).
- A check is retried on the other instance after a connection error only, never after a timeout.
- `proxy_intercept_errors` stays off, so the API's own 401, 403 and 500 are never rewritten.

## Consequences

- The API behind the edge knows nothing about limits.
- Every request crosses the edge twice, so the edge may saturate first. It needs keepalive to both upstreams.
- The mapping can fail without any error, so the smoke test must prove a 429, not only a 200.
- The edge holds one piece of policy: what a route does when the limiter is gone. It cannot live in the limiter.
- A connection that breaks after the limiter counted can count one request twice. Accepted.
