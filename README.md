# rate-limiter

A system-design lab: a rate limiter that grows in measured stages, from one instance counting in memory to shared Redis shards.
Each stage is a release train with a load-test result next to it, and records what broke first and why.
It follows [url-shortener](https://github.com/natsaros7/url-shortener), the first system in the series.

**Status:** the skeleton. The service starts and reports health, and has no use case yet.

## Architecture

```mermaid
flowchart LR
    client([client]) -->|":8083"| edge["edge (nginx)"]
    edge --> limiter["limiter-service<br/>(Spring Boot)"]
    subgraph obs["profile: observability"]
        prom[Prometheus] --> graf[Grafana]
        cadv[cAdvisor]
    end
    prom -.->|scrapes| limiter
    prom -.->|"container CPU, memory"| cadv
    k6["k6 (load suite)"] -.->|remote write| prom
```

`/internal` and `/actuator` are closed at the edge. Every port is bound to `127.0.0.1`.

## Stages

| Stage | Theme | Result |
|---|---|---|
| v1 | One instance, counts in memory | planned |
| v2 | Two instances, counts in shared Redis | planned |
| v3 | Four algorithms compared on the same traffic | planned |
| v4 | What happens when Redis fails | planned |
| v5 | Hot keys on a sharded Redis | planned |

The [design](docs/superpowers/specs/2026-12-30-rate-limiter-design.md) says what each stage measures. From v1 on, the edge asks limiter-service
whether a request may pass and forwards it to an API that does not know the limiter exists.

## Run it

Needs Docker. `local` builds the service from the working tree.

```bash
scripts/stack-up.sh local
scripts/smoke.sh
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
edge/                    nginx config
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
