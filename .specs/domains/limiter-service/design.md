# limiter-service — Design (as-built)

> Path `services/limiter-service/`, unreleased, grounded on `e788806` 2026-12-30.
> Decisions: [ADR 0002](../../../docs/adr/0002-decision-service-behind-the-edge.md), [ADR 0003](../../../docs/adr/0003-client-identity.md) (both for v1).

## Stack

Java 25, Spring Boot 4.2.0 (webmvc, validation, actuator), Micrometer Prometheus registry. Tests: JUnit 5, ArchUnit, jqwik
(`services/limiter-service/pom.xml`). Image: multi-stage, layered jar, Temurin 25 JRE, non-root (`services/limiter-service/Dockerfile`).

## Behaviour

An empty service. The layers `domain/`, `application/`, `adapter/`, `config/` are described in the design spec (`docs/superpowers/specs/2026-12-30-rate-limiter-design.md:296-305`) and enforced by
`services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/ArchitectureTest.java`: a layer's rule applies from the first class in it.

## Public interface

- **HTTP**: actuator health and Prometheus metrics, inside the compose network only.

## Data

None.

## Config / ports

No settings of its own. Port in [`system/architecture.md`](../../system/architecture.md). Limits: `releases/compose.template.yml:7-8`.
