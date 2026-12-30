#!/usr/bin/env bash
# Black-box checks through the edge. Each stage adds its own use cases above the closed-path checks.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
BASE=${1:-http://localhost:$EDGE_PORT}
status() { curl -s --max-time 10 -o /dev/null -w '%{http_code}' "$@" || true; }

# the service answers unknown paths with a ProblemDetail, the edge's own 404 is HTML: this proves the request got through
type=$(curl -s --max-time 10 -o /dev/null -w '%{http_code} %{content_type}' "$BASE/api/unknown" || true)
[[ $type == "404 application/problem+json"* ]] || fail "GET /api/unknown expected a 404 ProblemDetail from the service, got: $type"

# "/;x/..." passes the edge's regex; only Spring's path handling keeps it off the actuator, so a Boot bump must not change that
for path in /internal/x /actuator /actuator/health "/actuator;a=b/health" /actuator/prometheus "/;x/actuator/prometheus" "/;x/internal/x"; do
  code=$(status "$BASE$path")
  [[ $code == 404 ]] || fail "$path must not be routed (expected 404, got $code)"
done
echo "smoke OK"
