# limiter-service — Design (as-built)

> Path `services/limiter-service/`, unreleased, grounded on `7e33632` 2026-12-31.
> Decisions: [ADR 0002](../../../docs/adr/0002-decision-service-behind-the-edge.md), [ADR 0003](../../../docs/adr/0003-client-identity.md).

## Stack

Java 25, Spring Boot 4.2.0 (webmvc, validation, actuator), Micrometer Prometheus registry. Tests: JUnit 5, ArchUnit, jqwik
(`services/limiter-service/pom.xml`). Image: multi-stage, layered jar, Temurin 25 JRE, non-root (`services/limiter-service/Dockerfile`).

## Behaviour

One use case, `CheckQuota`: find the rule for the path and plan, resolve the client, count in memory, answer. Two known limits are wanted, because
later stages fix them: a second instance doubles every limit (v2), and a burst at the window edge gets twice the limit through (v3).
A restart resets all counts.

The layers `domain/`, `application/`, `adapter/`, `config/` are described in the design spec (`docs/superpowers/specs/2026-12-30-rate-limiter-design.md:296-305`) and enforced by
`services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/ArchitectureTest.java`: a layer's rule applies from the first class in it.

## Public interface

- **HTTP**: `GET /internal/check` for the edge only, with the contract in ADR 0002; actuator health and Prometheus metrics, inside the compose network only.

## Data

Counters in memory only.

## Config / ports

`limiter.*` in `services/limiter-service/src/main/resources/application.yml:35-55`: key counts and rules; `max-counters` and `sweep-interval` have defaults. Port in [`system/architecture.md`](../../system/architecture.md). Limits: `releases/compose.template.yml:7-8`.
