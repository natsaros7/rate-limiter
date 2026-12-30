# Project profile

status: active
phase: done
grounded: e788806 on build/skeleton, 2026-12-30
agent: Claude Code, Specter kit 0.18.0

## Facts

| Fact | Evidence | Confidence | Open question |
|---|---|---|---|
| Single repo, Maven monorepo with one module, no use case yet | `pom.xml:21` | high | |
| Copied from the series skeleton (natsaros7/news-feed@9649ab3) without its database | commit `e788806` | high | |
| Java 25, Spring Boot 4.2.0; the JDK is pinned in `.sdkmanrc` | `pom.xml:9`, `.sdkmanrc:2` | high | |
| No API description file; the edge-limiter contract is in ADR 0002 | `docs/adr/0002-decision-service-behind-the-edge.md` | high | |
| CI/CD consumes: pinned images, built by `release.yml` from an admin's tag; nothing is deployed | `.github/workflows/release.yml`, `docs/adr/0004-release-steps-from-a-script.md` | high | |
| Rulesets: main takes changes only by pull request with one approval; only admins update main, create tags, or write branches outside `orch/` | cmd `gh api repos/natsaros7/rate-limiter/rulesets` (2026-12-30) | high | |
| No status check is required before a merge | same command: no `required_status_checks` rule | high | see UNKNOWN |
| Public repo; private vulnerability reporting is on | cmd `gh api repos/natsaros7/rate-limiter/private-vulnerability-reporting` (2026-12-30) | high | |

## Domain map

| Domain | Path | Kind | Contracts | Depends on | REQ prefix | Confidence |
|---|---|---|---|---|---|---|
| limiter-service | `services/limiter-service/` | deployable | actuator only; `/internal/check` from v1 | none | LIM | high |
| edge | `edge/`, `demo-api/` from v1 | config only | the public URL surface | limiter-service | EDGE | high |
| releases | `releases/`, `scripts/`, `load/`, `observability/`, `docs/load/`, `.github/`, `project.env` | delivery and measurement | script names, `train.env` keys | the images | REL | high |

## Interview log

The maintainer asked for the same setup as url-shortener (2026-12-30), so its answers were taken over instead of asking again.

| Date | Q | Question | Answer | Effect |
|---|---|---|---|---|
| 2026-12-30 | Q1, Q3 | Requirements and architecture authority | assumed from url-shortener: design spec and `features/`; ADRs win | D-SETUP-2, D-SETUP-3 |
| 2026-12-30 | Q4 | The gate | assumed from url-shortener, commands from the skeleton's `CLAUDE.md` | D-SETUP-4 |
| 2026-12-30 | Q6, Q7 | Spec threshold and hook | assumed from url-shortener: 15 LOC, block | `spec-kit.json`, D-SETUP-5 |
| 2026-12-30 | Q9 | How CI/CD consumes the repo | read in the workflows and ADR 0004 | spec-rules §7 |
| 2026-12-30 | Q10 | Autonomy profile | assumed from url-shortener; client lookup and address parsing added to the critical tier | `steering/autonomy.md` |
| 2026-12-30 | Q11, Q12 | Endpoint security, `SECURITY.md` | assumed: no wrapping; the file came with the skeleton | none |
| 2026-12-30 | Phase 4 | Approve the domain map | assumed; the maintainer sees it in the setup pull request | `domains/` |

## UNKNOWN

- Whether CI should be a required check on main: not asked yet, for the maintainer
