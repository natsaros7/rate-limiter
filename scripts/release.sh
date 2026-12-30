#!/usr/bin/env bash
# The steps of a release, run with the gh login of an admin: no workflow here may open a PR or create a tag (ADR 0004).
#   release.sh pr      release-please's PR: version bump and changelog of every service with releasable commits
#   release.sh tag     after that PR is merged: a tag and a GitHub release per service; each tag starts release.yml, which pushes the image
#   release.sh train   after release.yml is green: a new train folder, as a PR
# pr and tag take --dry-run, which only prints what would happen.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
usage="usage: release.sh pr|tag [--dry-run] | train"
step=${1:?$usage}; shift
cd "$ROOT"
repo=$(gh repo view --json nameWithOwner -q .nameWithOwner)

release_please() {
  token=$(mktemp); trap 'rm -f "$token"' EXIT
  gh auth token > "$token" # release-please reads a token from a path, which keeps it out of the process list
  # installed from the lockfile, without install scripts: this code runs with an admin's token
  npm ci --silent --ignore-scripts --prefix "$ROOT/scripts/release-please"
  "$ROOT/scripts/release-please/node_modules/.bin/release-please" "$@" --token="$token" --repo-url="$repo" --target-branch=main \
    --config-file=release-please-config.json --manifest-file=.release-please-manifest.json
}

case $step in
  pr)  release_please release-pr "$@" ;;
  tag) release_please github-release "$@" ;;
  train)
    git fetch -q origin main
    [[ -z $(git status --porcelain) && $(git rev-parse HEAD) == $(git rev-parse origin/main) ]] \
      || fail "run this on a clean checkout of origin/main"
    dir=$(scripts/cut-train.sh); train=$(basename "$dir")
    git switch -q -c "train/$train"
    git add "$dir" && git commit -q -m "chore(releases): train $train"
    git push -q -u origin "train/$train"
    gh pr create --base main --head "train/$train" --title "chore(releases): train $train" \
      --body "Pins the released image of every service. CI starts this train and runs the smoke test." ;;
  *) fail "$usage" ;;
esac
