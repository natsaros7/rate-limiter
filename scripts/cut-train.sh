#!/usr/bin/env bash
# Usage: cut-train.sh  -> creates releases/<YYYY.MM.N>/ from the released versions and prints its path.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
month=$(date -u +%Y.%m)
# shortcut: a second train cut before the first train PR merges picks the same number and its branch fails; add a unique suffix if releases get that frequent
last=$(find "$ROOT/releases" -maxdepth 1 -type d -name "$month.*" | sed 's/.*\.//' | sort -n | tail -1)
dir="$ROOT/releases/$month.$(( ${last:-0} + 1 ))"
versions=$(for svc in $(services); do
  v=$(jq -er --arg k "services/$svc" '.[$k]' "$ROOT/.release-please-manifest.json") || fail "$svc is not in .release-please-manifest.json"
  [[ $v != 0.0.0 ]] || fail "$svc has no release yet"
  # a tag in the registry can be overwritten, a digest cannot
  digest=$(docker buildx imagetools inspect "$(image "$svc"):$v" --format '{{.Manifest.Digest}}') || fail "no image $(image "$svc"):$v, is release.yml green?"
  [[ $digest == sha256:* ]] || fail "unexpected digest for $svc: $digest"
  echo "$(version_var "$svc")=$v@$digest"
done)
mkdir "$dir"
cp "$ROOT/releases/compose.template.yml" "$dir/compose.yml"
cp "$ROOT/edge/nginx.conf" "$dir/nginx.conf"
cp "$ROOT/demo-api/nginx.conf" "$dir/demo-api.conf"
{ echo "$versions"
  printf 'STAGE=\nCOMPOSE_PROFILES=\nEDGE_CONF=./nginx.conf\nDEMO_API_CONF=./demo-api.conf\nOBS_DIR=../../observability\n'
  grep -E '^[A-Z_]+_PORT=' "$ROOT/project.env"; } > "$dir/train.env"
echo "$dir"
