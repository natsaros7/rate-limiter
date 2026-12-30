# Steering — Decisions

The record of what was settled, and why. Read it before you open a question it already answers.

- **A decision changes only by a new dated row that supersedes the old one.** Never edit or delete a settled row: add
  the new row under today's heading, put the old id in its "Supersedes" cell, and keep the old row as history.
- Ids are `D-<id>`, where `<id>` is uppercase letters and digits in hyphen-joined groups with at least one digit (a
  number, or a topic and a number). `D-DAY` in prose is not an id, and neither is one inside another id, such as `REQ-D-01`. Cite them as `Decision: D-<id>` in requirements, designs and PR descriptions.
- "Where it lands" names the `[REQ-…]` ids (and anything else, in words) the decision governs. Each REQ named there
  cites the decision back in its definition.
- "Checked by" is optional. It names the row(s) of the Gates table in `steering/spec-rules.md` (its `#`, its Gate name,
  or both; comma-separated) that fail if the decision is broken. Empty means no gate checks it. A name that is no gate row fails the lint.
- Only decisions that are settled go here. An open question stays in the feature's "Open decisions" until its owner
  answers it.

`spec_lint.py` checks this file once it holds a decision row: every cited `D-<id>` has a row, and every REQ in "Where it lands" is
defined. With `"decisions": {"backlinks": true}` in `.specs/spec-kit.json` (or `"warn"`), it also checks the back-links. `"decisions": {"enabled": false}` turns the checks off.

## 2026-12-30: Setup

The maintainer asked for this repo to work like url-shortener, so its setup answers (`D-SETUP-*` there) are the defaults here.

| ID | Decision | Why | Where it lands | Checked by | Supersedes |
|---|---|---|---|---|---|
| D-SETUP-1 | The domains are limiter-service (LIM), edge (EDGE) and releases (REL). demo-api is part of edge: it is nginx answering fixed bodies | One domain per deployable, plus the URL surface and the delivery tooling | `domains/`, `system/architecture.md` | | |
| D-SETUP-2 | The approved design spec covers all stages; each stage gets its specs in `features/`. No tracker, no external ID scheme | The design was approved as a whole on 2026-12-30 | `domains/*/requirements.md`; no `system/traceability.md` | | |
| D-SETUP-3 | ADRs in `docs/adr/` are the architecture authority and win over the design spec | Same as url-shortener | `steering/spec-rules.md` §4 | | |
| D-SETUP-4 | The gate rows source `scripts/gate-env.sh`, keep their own exit status, and leave out the observability gate until specter#735 | The same rows run on the Mac and in the factory's gate container | `steering/spec-rules.md` §7 | S1, G1, G3 | |
| D-SETUP-5 | The spec-sync pre-commit hook blocks code commits without a spec update | Same as url-shortener; agents commit here | `spec-kit.json` | | |
| D-SETUP-6 | The maintainer's session does the load runs, the published results and every task that edits a guarded file or a shell script; all other tasks go through the factory | The factory has no k6 and no `colima ssh`, and stops at guarded files such as the scripts its gates run | `features/*/tasks.md` | | |
