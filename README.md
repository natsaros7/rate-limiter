# rate-limiter

A system-design lab: a rate limiter that grows in measured stages, from one instance counting in memory to shared Redis shards.
Each stage is a release train with a load-test result next to it, and records what broke first and why.
It follows [url-shortener](https://github.com/natsaros7/url-shortener), the first system in the series.

**Status:** stage v1 is built: one instance limits correctly from memory. Its load tests come next.

## Architecture

```mermaid
flowchart LR
    client([client]) -->|":8083"| edge["edge (nginx)"]
    edge -->|"1. may this pass?"| limiter["limiter-service<br/>(Spring Boot, counts in memory)"]
    edge -->|"2. yes: forward"| api["demo-api<br/>(nginx, fixed answers)"]
    edge -->|"2. no: 429 + Retry-After"| client
    subgraph obs["profile: observability"]
        prom[Prometheus] --> graf[Grafana]
        cadv[cAdvisor]
    end
    prom -.->|scrapes| limiter
    prom -.->|"container CPU, memory"| cadv
    k6["k6 (load suite)"] -.->|remote write| prom
```

| Route | Limit | Counted per | When the limiter is gone |
|---|---|---|---|
| `/api/search` | 100 per minute, 1,000 with a pro key | known API key, else IP address | passes without a limit |
| `/api/login` | 10 per minute | IP address | answers 503 |

Keys `demo-00001` to `demo-01000` are pro, `demo-01001` to `demo-10000` are free. Responses carry the `RateLimit` headers of
[draft-ietf-httpapi-ratelimit-headers-12](https://www.ietf.org/archive/id/draft-ietf-httpapi-ratelimit-headers-12.html). Every other path answers 404 at the
edge, and every port is bound to `127.0.0.1`.

## Stages

| Stage | Theme | Result |
|---|---|---|
| v1 | One instance, counts in memory | built, load tests next |
| v2 | Two instances, counts in shared Redis | planned |
| v3 | Four algorithms compared on the same traffic | planned |
| v4 | What happens when Redis fails | planned |
| v5 | Hot keys on a sharded Redis | planned |

The [design](docs/superpowers/specs/2026-12-30-rate-limiter-design.md) says what each stage measures. The API behind the edge does not know the limiter exists.

## Run it

Needs Docker. `local` builds the service from the working tree.

```bash
scripts/stack-up.sh local
scripts/smoke.sh             # on a fresh stack; stops the limiter for a moment
curl -i -H 'X-Api-Key: demo-00001' http://localhost:8083/api/search
scripts/stack-down.sh        # volumes are kept
```

With `COMPOSE_PROFILES=observability` set, `stack-up.sh` also starts Grafana on http://localhost:3003. Ports are in [`project.env`](project.env).

## Build and test

Java 25 comes from [`.sdkmanrc`](.sdkmanrc) (`sdk env install`).

```bash
TZ=UTC ./mvnw -B -ntp clean verify
```

## Project structure

```
project.env              name, ports and load limit of this repo
services/                limiter-service: Spring Boot, Dockerfile
edge/                    nginx config: asks the limiter, enforces the answer
demo-api/                nginx config: the fixed-answer API behind the edge
releases/                compose template, one folder per train, results
observability/           Prometheus and Grafana provisioning
load/                    k6: lib.js is the harness, main.js the traffic
scripts/                 stack, smoke, load and release scripts
docs/adr/                architecture decisions
.specs/                  requirements and specs per stage, start at its README
docs/load/               load journal and its validity rules
```

## License

[MIT](LICENSE)
