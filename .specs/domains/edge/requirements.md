# edge — Requirements (as-built)

What the edge and demo-api do today, with evidence.

| ID | Capability | Evidence |
|---|---|---|
| [REQ-EDGE-01] | The edge is the only published entry point to the services, bound to 127.0.0.1 | `releases/compose.template.yml:35-40` |
| [REQ-EDGE-02] | Only `/api/search`, `/api/login` and `/status/` are routed. Every other path answers 404 at the edge, the check and the actuator included | `edge/nginx.conf:62-127`, `scripts/smoke.sh:74-77` |
| [REQ-EDGE-03] | Every routed request is first checked with limiter-service. The check gets the matched route's path, the connection's address and a plausible API key, and no other client header | `edge/nginx.conf:89-107`, `scripts/smoke.sh:31-40`, `scripts/smoke.sh:50-53` |
| [REQ-EDGE-04] | Upstream connections are reused, with an idle timeout below the upstream's | `edge/nginx.conf:7-23` |
| [REQ-EDGE-05] | A refusal reaches the client as 429 with `RateLimit-Policy`, `RateLimit`, `Retry-After` and a `quota-exceeded` problem body naming the rule | `edge/nginx.conf:53-58`, `edge/nginx.conf:109-113`, `scripts/smoke.sh:42-48` |
| [REQ-EDGE-06] | A recreated service is followed within about 10 s, without an edge restart | `edge/nginx.conf:4-10` |
| [REQ-EDGE-07] | When the check fails or does not answer within 100 ms, a search passes without a limit and a login answers 503 | `edge/nginx.conf:62-79`, `edge/nginx.conf:115-125`, `scripts/smoke.sh:61-72` |
| [REQ-EDGE-08] | demo-api's own 401, 403 and 500 reach the client unchanged | `edge/nginx.conf:60`, `demo-api/nginx.conf`, `scripts/smoke.sh:55-59` |
