# 0001. Monorepo with per-component releases and release trains

- Status: Accepted
- Date: 2026-12-30

## Context

The system grows in measured stages. Every stage must stay runnable on the same machine, so it can be measured again
later. A visitor should be able to clone, build and run the repo without a token.

## Options

| Option | Why it lost or won |
|---|---|
| One repo per service plus a releases repo | Closest to a large organisation, at the cost of several repos and CI setups per system. That practice is not a goal. Rejected. |
| A new layout for this system | Nothing in this system needs one, and results would be harder to compare across the series. Rejected. |
| The layout of url-shortener: one repo per system, a version per component, trains | Already proven there through a full stage. Chosen. |

## Decision

Adopt [url-shortener's ADR 0001](https://github.com/natsaros7/url-shortener/blob/main/docs/adr/0001-monorepo-with-release-trains.md):

- Each component has its own version and tag. Images and tags are never overwritten.
- A train is a folder `releases/<YYYY.MM.N>/` that pins every version with its image digest and holds its own compose file and edge config. It does not change after its merge.
- A finished stage marks its train `STAGE=vN`, with its load numbers in `releases/README.md`.
- Stages are successive states of `main`, not feature switches.

What differs is who runs the release steps: see [ADR 0004](0004-release-steps-from-a-script.md).

## Consequences

- Any stage starts with one command and can be measured again.
- Old trains pin old images, so the registry must keep them.
