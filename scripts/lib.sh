# Sourced by the scripts beside it. Sets ROOT, loads project.env and defines the helpers they share.
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
while IFS='=' read -r key value; do
  [[ $key =~ ^[A-Z][A-Z0-9_]*$ ]] || continue
  [[ -n ${!key+x} ]] || export "$key=$value"
done < "$ROOT/project.env"
unset key value

fail() { echo "FAIL: $*" >&2; exit 1; }
services() { for d in "$ROOT"/services/*/; do basename "$d"; done; }         # limiter-service
version_var() { tr 'a-z-' 'A-Z_' <<<"$1"; }                                  # limiter-service -> LIMITER_SERVICE
image() { echo "ghcr.io/natsaros7/$PROJECT-$1"; }
