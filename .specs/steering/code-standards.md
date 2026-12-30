# Steering — Code standards

Index only. The linked sources are authoritative; don't restate them here.

| Topic | Source |
|---|---|
| Gates | spec-rules §7; for people, `CLAUDE.md` `## Gates` |
| Formatting | `.editorconfig:1-15` |
| Compiler warnings, Java and Maven floor, dependency convergence, no SNAPSHOT deps | `pom.xml:54`, `pom.xml:159-169` |
| Architecture rules (enforced) | `services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/ArchitectureTest.java`, `services/limiter-service/src/test/resources/archunit.properties:1` |
| Java: `final` locals, constructor injection, records for values, `@ConfigurationProperties` over `@Value` | convention, `services/limiter-service/src/main/java/org/poc/ratelimiter/limiter/LimiterServiceApplication.java:8` scans for the properties |
| Tests: TDD, `should_doX_when_Y`, `*Test` in surefire and `*IT` in failsafe, jqwik property tests, a real Redis from v2 on | `docs/superpowers/specs/2026-12-30-rate-limiter-design.md:324-333`, `pom.xml:63-66` |
| Coverage | JaCoCo line ≥ 85% per module, unit + IT: `pom.xml:138-139` |
| CI | `.github/workflows/ci.yml:29`, `.github/workflows/ci.yml:49-52` |
| Known limits taken on purpose | a `shortcut: <limit>, <upgrade trigger>` comment |
| Commits | Conventional Commits, scopes `limiter-service`, `edge`, `releases`, `build`; release-please derives versions from them (`release-please-config.json`) |
