# rate-limiter — Architecture

> Grounded on `7e33632` 2026-12-31. Authority: ADRs in [`docs/adr/`](../../docs/adr/), then the design spec
> [`docs/superpowers/specs/2026-12-30-rate-limiter-design.md`](../../docs/superpowers/specs/2026-12-30-rate-limiter-design.md). Where this summarises, the source wins.

## Overview

A public system-design lab: a rate limiter grown in measured stages (`docs/superpowers/specs/2026-12-30-rate-limiter-design.md:159-176`). Stage v1 is built, not yet
measured: the nginx edge asks limiter-service whether a request may pass and forwards it to demo-api (ADR 0002). Run with Docker Compose.

## Domain map

| Domain | Kind | Responsibility | Spec |
|---|---|---|---|
| limiter-service | deployable | Decides per client and rule whether a request may pass | [`domains/limiter-service/`](../domains/limiter-service/design.md) |
| edge | config only (nginx) | The public URL surface, and the limiter's answer turned into 429, pass or refuse; also demo-api, the API behind it | [`domains/edge/`](../domains/edge/design.md) |
| releases | delivery and measurement | Trains, compose stack, observability, load suite, scripts, CI | [`domains/releases/`](../domains/releases/design.md) |

Repo-wide build files belong to no domain: `pom.xml`, `.mvn/`, `mvnw`, `.sdkmanrc`, `project.env`.

## Master diagram (protocols, no ports)

```mermaid
flowchart LR
  client([client]) -- HTTP --> edge["edge (nginx)"]
  edge -- "1. may this pass? HTTP/1.1 keepalive" --> lim["limiter-service"]
  edge -- "2. HTTP/1.1 keepalive" --> api["demo-api (nginx)"]
  subgraph obs["compose profile: observability"]
    prom[Prometheus] --> graf[Grafana]
    cadv[cAdvisor]
  end
  prom -. "HTTP scrape" .-> lim
  prom -. "HTTP scrape" .-> cadv
  k6["k6 (load suite)"] -- HTTP --> edge
  k6 -. "Prometheus remote write" .-> prom
```

## Component registry (ports and endpoints live here only)

| Component | Path | Stack | Key deps | Ports / endpoints |
|---|---|---|---|---|
| limiter-service 0.0.0 (unreleased) | `services/limiter-service/` | Java 25, Spring Boot 4.2 (webmvc, validation, actuator), Micrometer Prometheus | none | 8080 in the compose network; `/internal/check`, `/actuator/health`, `/actuator/prometheus` |
| edge | `edge/nginx.conf`, copied per train | nginx 1.31 alpine-slim | limiter-service, demo-api | listens 80; published 127.0.0.1:8083 (`project.env:4`) |
| demo-api | `demo-api/nginx.conf`, copied per train | nginx 1.31 alpine-slim, fixed answers | none | 80 in the compose network |
| prometheus | `observability/prometheus.yml` | Prometheus 3 | limiter-service, cadvisor | 127.0.0.1:9093 |
| grafana | `observability/grafana/` | Grafana 13, anonymous viewer | prometheus | 127.0.0.1:3003; dashboards `overview`, `jvm`, `k6` |
| cadvisor | `releases/compose.template.yml` | cAdvisor (digest-pinned) | Docker host | 8080 in the compose network |
| k6 | `load/`, run by `scripts/load.sh` | k6 2.4 in Docker | edge, prometheus | joins the compose network |
