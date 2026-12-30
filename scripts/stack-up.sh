#!/usr/bin/env bash
# Usage: stack-up.sh <train-dir|local>. `local` builds every service from the working tree.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
case ${1:?usage: stack-up.sh <train-dir|local>} in
  local)
    for svc in $(services); do
      docker build -f "$ROOT/services/$svc/Dockerfile" -t "$(image "$svc"):local" "$ROOT"
      export "$(version_var "$svc")=local"
    done
    docker compose -p "$PROJECT" --env-file "$ROOT/project.env" -f "$ROOT/releases/compose.template.yml" up -d --wait ;;
  *)
    dir=$(cd "$1" && pwd)
    docker compose -p "$PROJECT" --env-file "$dir/train.env" -f "$dir/compose.yml" up -d --wait ;;
esac
