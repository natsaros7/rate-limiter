# 0004. A script runs the release steps, workflows only build

- Status: Accepted
- Date: 2026-12-30

## Context

A release needs a version pull request, a tag per released service, the images, and a pull request for the train that pins them.
In url-shortener workflows do all of it with `GITHUB_TOKEN`. In this repo that token cannot: GitHub Actions may not
create or approve pull requests, and rulesets let only admins create tags and most branches. Both limits exist because an
agent also works in this repo, and neither it nor a workflow should be able to get its own change past review or publish it.

## Options

| Option | Why it lost or won |
|---|---|
| Loosen the rules for GitHub Actions | Fully automatic. It gives up the protection above, and a pull request opened with `GITHUB_TOKEN` starts without a CI run until someone approves it. Rejected. |
| A GitHub App of its own for releases, on the bypass list | Automatic, with a normal CI run. It is one more app to look after, and its private key would sit in the secrets of a public repo. Rejected; reopen if releases become frequent. |
| `scripts/release.sh`, run on an admin's machine | Uses the `gh` login that is already there and stores no secret. CI runs normally. Someone has to run each step. Chosen. |

## Decision

1. `scripts/release.sh pr` runs release-please, which opens or updates the version pull request.
2. After its merge, `scripts/release.sh tag` creates a tag and a GitHub release for each released service.
3. Each tag starts `release.yml`, which builds that service's image and pushes it. It refuses a version that already exists. GitHub creates a new package as private, so after a service's first release an admin makes its package public once.
4. `scripts/release.sh train` cuts the train, which pins each image by digest because a registry tag can be overwritten, and opens its pull request. CI starts exactly that train and runs the smoke test.

## Consequences

- No workflow has write access to the repo. The only write is `packages: write`, in the image job.
- A release waits until an admin runs the next step.
- A train is smoke-tested in its pull request, so a broken one is visible there before anyone merges it.
- The pull requests and tags belong to that admin's account.
- This holds while the agent's GitHub App has neither the `workflows` nor the `packages` permission: with either it could push an image itself.
  If one is ever granted, `release.yml` must sign its images and `cut-train.sh` must verify the signature first.
