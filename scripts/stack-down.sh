#!/usr/bin/env bash
# Stops whichever stack of this repo runs. Volumes are kept.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
docker compose -p "$PROJECT" down --remove-orphans
