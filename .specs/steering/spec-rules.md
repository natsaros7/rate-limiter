# Steering — Spec rules (spec-first)

How changes are proposed, designed and tracked in rate-limiter. It wraps the project's existing gates and doesn't replace them.

## 1. When a spec is required

| Change | Spec? |
|---|---|
| Trivial: ≤ 15 LOC, one file, no API, edge or compose change | No. Edit directly; still pass the Definition of Done. |
| Non-trivial: > 15 LOC **or** several files **or** any change to the API, the edge-limiter contract, `edge/nginx.conf`, `releases/compose.template.yml` or a domain boundary. Every stage is a feature | **Yes**, before touching code (`kit/playbooks/new-feature.md`). |

## 2. Feature layout

```
.specs/features/<id>-<summary>/
├── requirements.md   # WHAT & WHY: evidence, user story, [REQ-<FEAT>-NN] + acceptance
├── design.md         # HOW: every REQ traced to components/interfaces; tests; rollout; doc impact
├── tasks.md          # atomic `- [ ]` tasks, each linked to a REQ
└── AGENT_PROMPT.md   # optional: a standalone brief for an autonomous implementer
```

Folder names are kebab-case and start with the stage, e.g. `v1-memory-limiter`. No tracker.
Acceptance criteria are testable. `design.md` must not contradict the architecture authority (§4).

## 3. Execution

One task at a time (`kit/playbooks/next-task.md`). Tick it when code and tests are in and the gate is green.
Refactors are characterised first: a safety net on the unchanged code, in its own commit, which the refactor must pass unchanged.

## 4. Decision authority

ADRs in `docs/adr/`; the maintainer decides. The approved design spec `docs/superpowers/specs/2026-12-30-rate-limiter-design.md` covers all stages; where an ADR differs, the ADR wins. A design that needs a new architectural decision
raises one (an ADR, or the project's equivalent) before implementation. Settled decisions that are not ADRs go in
`steering/decisions.md` (template `kit/templates/steering/decisions.md`): cite them by id, and change one only by a new
dated row that supersedes it.

## 5. Domains vs features

`domains/` = **as-built** (living documentation). `features/` = **proposed change**. When a feature lands, fold it into
`domains/`; the feature folder becomes history.

## 6. Grounding

Pull the main branch before asserting code facts. Cite `path:line`. Never assume an API, config key or feature exists.

## 7. Definition of Done

1. Every gate below exits 0. `python3 .specs/kit/scripts/gates.py` runs them in order, stops at the first failure and
   prints a `### Gates` block for the PR description, red runs too (rows after a failure read `not run`). Put the
   cheapest rows first: the run stops at the first failure. One command per row, in backticks; write a `|` inside a command
   as `\|`. `gates.py` executes these commands with `sh -c` from the project root, and nothing else: treat this table
   like code, and read it before running `gates.py` on a branch you didn't write.

   | # | Gate | Command |
   |---|---|---|
   | S1 | Spec lint | `python3 .specs/kit/scripts/spec_lint.py --cites` |
   | G1 | Build + unit + IT + ArchUnit + coverage | `. scripts/gate-env.sh && TZ=UTC ./mvnw -B -ntp clean verify` |
   | G3 | Stack smoke | `nc -z 127.0.0.1 8083 && { echo "port 8083 busy: another stack is up, nothing started" >&2; exit 1; }; . scripts/gate-env.sh \|\| exit 1; EDGE_CONF= OBS_DIR= scripts/stack-up.sh local && scripts/smoke.sh; rc=$?; scripts/stack-down.sh; exit $rc` |

   Numbers follow the series: G2 (contracts) does not exist here. The rows run on the Mac and in the factory's gate container,
   because `scripts/gate-env.sh` pins the JDK and Docker socket only on macOS.

   **Disabled gates** (not run by `gates.py`):
   - G4 Observability profile: runs from `CLAUDE.md` `## Gates` on the Mac and in CI (`.github/workflows/ci.yml:49-52`). It returns to
     the table when specter#735 lets the factory's gate container run it.

   <!-- Optional `| Runs on |` column: backticked globs per row (`src/*` `pom.xml`). `gates.py --scope REF` then runs a row
        only when a path changed since REF matches one of its globs; an empty cell runs the row always. A path no glob
        claims, or a change to this file or to the kit's gates.py, gates_head.py, tiers.py or spec_lint.py, runs every row. -->
   <!-- Where endpoint security scans every process launch, wrap heavy rows in `docker run --rm --memory 2g -v "$PWD":/src:ro <image>`
        and copy /src to the container's /tmp first. Colima and similar runtimes share only $HOME: a clone elsewhere mounts empty. -->

2. `tasks.md` fully ticked and `Status: Done <date> (<branch, commit or PR>)` set; affected `domains/` (and `system/`) docs updated in the same commit (§8).
3. The change states `Deploy impact: none` or `Deploy impact: <job or env>: <what changes>`. CI/CD here consumes
   pinned images: a merge to main deploys nothing, and an admin runs each release step (ADR 0004). `edge/nginx.conf`,
   `releases/compose.template.yml` and the stack and train scripts reach the next train without a release of their own, so a change there is
   not `none`. If it is not `none`, the people who run CI/CD hear before the merge.
4. Fresh-context review on the diff. The reviewer's tier is the `Reviewer` column of the row `tiers.py` gives, run from a
   trusted copy of the kit at the base (`.specs/kit/docs/review-loop.md` step 3), from the Tiers table in `steering/autonomy.md`.

## 8. Keep specs in sync

Follow `kit/playbooks/sync.md`. Enforcement: the `pre-commit` hook (`spec_sync` = block), plus the
reviewer checking that the diff includes the spec update. If a spec statement becomes false and can't be fixed now,
add a dated Drift Register row.
