# Steering — Autonomy profile

What agents may do here without a human, and on what evidence. Editing this file is always a human-tier change.

## Knowledge
| Knowledge | Where | Read |
|---|---|---|
| Router | [router](../README.md) | start |
| Steering | [spec rules](spec-rules.md), [code standards](code-standards.md) | start |
| Decisions | [decisions](decisions.md), ADRs in [docs/adr](../../docs/adr/) | before a design |
| Design, all stages | [design spec](../../docs/superpowers/specs/2026-12-30-rate-limiter-design.md) | before a stage spec |
| Architecture tests | [ArchitectureTest](../../services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/ArchitectureTest.java), [its settings](../../services/limiter-service/src/test/resources/archunit.properties) | before a design |
| Measured results | [releases README](../../releases/README.md), [load journal](../../docs/load/README.md) | before a stage spec or a load run |
| Memory | [lessons](lessons.md) | start |

## Tiers
<!-- Keep lockfiles out of a `none` row: two changed lines can point a dependency at another tarball. Put the scripts your Gates commands run (test runners, lint scripts, CI config) in the last tier: ready.py compares Gates commands, not the scripts they call. -->
| Tier | Paths | Reviewer | Human |
|---|---|---|---|
| routine | `docs/*` `README.md` | standard | none |
| domain | `services/*` `load/*` `observability/*` `demo-api/*` | standard | spot |
| critical | `services/*/src/main/resources/*` `services/*/src/main/java/*/adapter/in/*` `services/*/src/main/java/*/domain/ClientId.java` `services/*/src/main/java/*/domain/RuleBook.java` `services/*/src/main/java/*/application/CheckService.java` `services/*/src/main/java/*/application/ClientResolver.java` `services/*/src/main/java/*/config/*` `services/*/src/test/java/*/ArchitectureTest.java` `services/*/src/test/resources/archunit*` `services/*/Dockerfile` `services/*/pom.xml` `pom.xml` `edge/*` `observability/prometheus.yml` `releases/compose.template.yml` `releases/2*` `releases/README.md` `scripts/*` `.github/*` `release-please-config.json` `.release-please-manifest.json` `.sdkmanrc` `.mvn/*` `mvnw*` `project.env` `docs/adr/*` `docs/load/README.md` `docs/superpowers/specs/2026-12-30-rate-limiter-design.md` `CODEOWNERS` | deep | required |

## Chores
Runs: on demand, by hand, as `python3 .specs/kit/scripts/gates.py --file .specs/steering/autonomy.md`.

| # | Gate | Command |
|---|---|---|
| C1 | Spec health | `python3 .specs/kit/scripts/spec_lint.py --cites && python3 .specs/kit/scripts/spec_report.py` |

## Guardrails
<!-- Specter records these; the platform enforces them. A row counts as declared when Enforced by names what enforces it (no <placeholder>) and Verified is a YYYY-MM-DD date. Until every row is declared, a tier with Human none is labelled spot. Human none also needs the lowest tier and an eligible Evidence row; every PR into the default branch needs an approval; for a none PR a non-required job runs `ready.py --range <base sha>...<head sha> --pr <pr text> --auto-merge` from a trusted worktree of the base and, on exit 0 only, approves with a non-agent identity and enables auto-merge (review-loop.md step 5). No such job or no chores: say so, e.g. "no such job, checked .github/workflows/", and date it. -->
| Guardrail | Enforced by | Verified |
|---|---|---|
| No direct or force push to the default branch | rulesets `main: PR and 1 approval` and `main: only admins update (O9)`; admins can bypass | 2026-12-30 |
| The Gates run as required checks before a merge | <required status checks> | <YYYY-MM-DD> |
| Every PR into the default branch needs an approval, dropped on a new commit; a human gives it, and only the `ready.py --auto-merge` job's identity (never an agent's) approves a PR labelled `none` | ruleset `main: PR and 1 approval` (stale approvals dropped, last push needs approval); no auto-merge job, checked `.github/workflows/` | 2026-12-30 |
| Agent credentials cannot approve or merge into the default branch; a script (never an agent) may merge a task PR into a story's integration branch at the bar | <bot account or token scope, and the merge bar `merge_bar.py`> | <YYYY-MM-DD> |
| Agent permissions come from the host's configuration, not from a prompt | <agent settings file or CI permissions> | <YYYY-MM-DD> |
| Agents cannot edit merged history or review records, or create tags or `refs/replace/` refs | <history protection, tag rules and the platform's review log> | <YYYY-MM-DD> |
| An agent job triggered by untrusted text (an issue, a PR, a comment, an outside contribution) runs read-only, without secrets; its writes go through a separate step that validates them | <CI permissions and the platform's safe-output step, or "no such job, checked <how>"> | <YYYY-MM-DD> |
| Scheduled chores run from a clean clone or the CI checkout of the default branch, never a working copy | <the scheduler entry, or "no chores, checked <how>"> | <YYYY-MM-DD> |

## Evidence
<!-- tiers.py --evidence reads merged history on merged_ref and gives each tier eligible, hold (<why>) or breach (<metric>). A row that keeps a <placeholder> is a hold, so no tier is eligible until you set numbers. Suggested start: Window 90, Min merged 20, Max reverted 2, Max escaped 5, Max human-caught 10. A Max cell of - is not checked. Optional trailing columns `Max files`, `Max lines` and `Max bytes` cap a change in a tier whose Human is `none` (defaults 3, 50 and 4000 changed bytes; - is the default): a larger change, or one that touches a Git LFS pointer, is labelled `spot`. -->
| Tier | Window (days) | Min merged | Max reverted % | Max escaped % | Max human-caught % |
|---|---|---|---|---|---|
| routine | <days> | <n> | <%> | <%> | <%> |
| domain | <days> | <n> | <%> | <%> | <%> |

## Tests
<!-- Optional. Path globs (in backticks) of test files; a change in a Human `none` tier that deletes or edits a line of one is labelled `spot`, only adding lines keeps `none`. Default: `tests/*`, `*/tests/*`, `test/*`, `*/test/*`, `__tests__/*`, `*/__tests__/*`, `spec/*`, `*/spec/*`, `*_test.*`, `*.test.*`, `*_spec.*`, `*.spec.*`, `test_*`, `*/test_*`, `conftest.py`, `*/conftest.py`. A deleted or re-moded test file and an added or changed `conftest.py` or `__init__.py` are `spot` too. An added line can still switch a test off (a skip marker): the reviewer's `complexity:` is the backstop. -->
