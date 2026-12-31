#!/usr/bin/env bash
# Usage: stack-up.sh <train-dir|local>. `local` builds every service from the working tree.
# For load runs: [RULES=roomy|tight] [INSTANCES=2] [CHECK=off] stack-up.sh ...
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
OVERRIDES=()
case ${RULES:-} in
  '') ;;
  roomy|tight) export RULES_FILE=$ROOT/load/rules-$RULES.yml; OVERRIDES+=(-f "$ROOT/load/rules.yml") ;;
  *) fail "RULES is roomy or tight, got: $RULES" ;;
esac
case ${INSTANCES:-1} in
  1) ;;
  2) OVERRIDES+=(-f "$ROOT/load/two-instances.yml") ;;
  *) fail "INSTANCES is 1 or 2, got: $INSTANCES" ;;
esac
# the edge config of the same stack minus the check, so a baseline run differs in nothing else; load.sh knows it by its name
check_off() {
  [[ ${CHECK:-on} == off ]] || return 0
  export EDGE_CONF=$ROOT/load/results/no-check.conf
  mkdir -p "$(dirname "$EDGE_CONF")"
  sed '/^ *auth_request \/_check;/d' "$1" > "$EDGE_CONF"
  if grep -E '^[[:space:]]*auth_request[[:space:]]' "$EDGE_CONF"; then fail "the check is still in $EDGE_CONF"; fi
}
case ${1:?usage: stack-up.sh <train-dir|local>} in
  local)
    check_off "$ROOT/edge/nginx.conf"
    for svc in $(services); do
      docker build -f "$ROOT/services/$svc/Dockerfile" -t "$(image "$svc"):local" "$ROOT"
      export "$(version_var "$svc")=local"
    done
    docker compose -p "$PROJECT" --env-file "$ROOT/project.env" -f "$ROOT/releases/compose.template.yml" ${OVERRIDES[@]+"${OVERRIDES[@]}"} up -d --wait ;;
  *)
    dir=$(cd "$1" && pwd)
    check_off "$dir/nginx.conf"
    docker compose -p "$PROJECT" --env-file "$dir/train.env" -f "$dir/compose.yml" ${OVERRIDES[@]+"${OVERRIDES[@]}"} up -d --wait ;;
esac
