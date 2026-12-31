#!/usr/bin/env bash
# Black-box checks through the edge, on a freshly started stack: the login limit must not be used up yet.
# Stops limiter-service for a moment and starts it again. Each stage adds its own use cases above the closed-path checks.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
BASE=${1:-http://localhost:$EDGE_PORT}
LIMITER=$PROJECT-limiter-service-1
status() { curl -s --path-as-is --max-time 10 -o /dev/null -w '%{http_code}' "$@" || true; }
answer() { curl -s --path-as-is --max-time 10 -i "$@" | tr -d '\r' || true; }                # status line, headers, body
header() { sed -n '/^$/q; s/^'"$1"': //Ip' <<<"$2"; }                                         # header <name> <answer>
expect() { local want=$1 got; shift; got=$(status "$@"); [[ $got == "$want" ]] || fail "$* expected $want, got $got"; }
available() { header RateLimit "$(answer "$@")" | sed -n 's/.*;a=\([0-9]*\);.*/\1/p'; }        # requests left

# the edge finds limiter-service through DNS a moment after it starts, and lets searches pass unlimited until then
wait_for_limiter() {
  for _ in $(seq 1 30); do
    [[ -n $(available "$BASE/api/search") ]] && return
    sleep 1
  done
  fail "searches carry no RateLimit header: limiter-service is not asked"
}
wait_for_limiter

# --- limits ---
got=$(answer "$BASE/api/search")
[[ $got == "HTTP/1.1 200"* ]] || fail "GET /api/search expected 200, got: $got"
[[ $(header RateLimit-Policy "$got") == '"search-free";q=100;w=60' ]] || fail "wrong RateLimit-Policy on a search: $got"
got=$(answer -H 'X-Api-Key: demo-00001' "$BASE/api/search")
[[ $(header RateLimit-Policy "$got") == '"search-pro";q=1000;w=60' ]] || fail "a pro key is not on the pro rule: $got"

# a caller cannot leave its counter: each request takes one from the same count
left=$(available "$BASE/api/search")
long_key=$(printf 'k%.0s' $(seq 1 7000))
for dodge in "X-Client-IP: 203.0.113.9" "X-Forwarded-For: 203.0.113.9" "X-Original-Path: /none" "X-Api-Key: unknown" "X-Api-Key: $long_key"; do
  now=$(available -H "$dodge" "$BASE/api//search")
  [[ $now == $((left - 1)) ]] || fail "${dodge:0:40} on /api//search expected $((left - 1)) left on the same counter, got '$now'"
  left=$now
done
now=$(available -X POST -d x=1 "$BASE/api/search?q=1")
[[ $now == $((left - 1)) ]] || fail "POST /api/search expected $((left - 1)) left on the same counter, got '$now'"

for _ in $(seq 1 10); do expect 200 -X POST -d user=a "$BASE/api/login"; done
got=$(answer -X POST -d user=a -H 'X-Api-Key: demo-00001' "$BASE/api/login")
[[ $got == "HTTP/1.1 429"* ]] || fail "login number 11 expected 429, got: $got"
[[ $(header Content-Type "$got") == application/problem+json ]] || fail "the 429 is not a problem body: $got"
[[ $(header RateLimit-Policy "$got") == '"login";q=10;w=60' && $(header RateLimit "$got") == '"login";a=0;w='* ]] || fail "the 429 lacks its RateLimit headers: $got"
[[ $(header Retry-After "$got") =~ ^[1-9][0-9]?$ ]] || fail "the 429 lacks Retry-After: $got"
jq -e '(.type | endswith("#quota-exceeded")) and .status == 429 and ."violated-policies" == ["login"]' >/dev/null <<<"$(sed '1,/^$/d' <<<"$got")" || fail "wrong 429 body: $got"

# a line break hidden in the path must not smuggle in a second check, which would count on a key of the caller's choice
status "$BASE/status/x%0D%0AX-Client-IP:%20203.0.113.9%0D%0A%0D%0AGET%20/internal/check%20HTTP/1.1%0D%0AHost:%20l%0D%0AX-Original-Path:%20/api/search%0D%0AX-Api-Key:%20demo-00002" >/dev/null
now=$(available -H 'X-Api-Key: demo-00002' "$BASE/api/search")
[[ $now == 999 ]] || fail "a check was smuggled in through the path: the first search with demo-00002 expected 999 left, got '$now'"

# --- the API's own errors are not the limiter's ---
for code in 401 403 500; do
  got=$(answer "$BASE/status/$code")
  [[ $got == "HTTP/1.1 $code"* && -z $(header RateLimit "$got") ]] || fail "/status/$code expected demo-api's own $code without limit headers, got: $got"
done

# --- the limiter hangs, then is gone: search passes, login closes, nobody waits ---
trap 'docker unpause "$LIMITER" >/dev/null 2>&1 || true; docker start "$LIMITER" >/dev/null 2>&1 || true' EXIT
for fault in pause stop; do
  docker "$fault" "$LIMITER" >/dev/null
  expect 200 --max-time 1 "$BASE/api/search"
  expect 503 --max-time 1 -X POST -d user=a "$BASE/api/login"
  expect 503 --max-time 1 "$BASE/status/403"
  [[ $fault == stop ]] || docker unpause "$LIMITER" >/dev/null
done
docker start "$LIMITER" >/dev/null
trap - EXIT
wait_for_limiter

# --- closed paths ---
for path in /internal/check /_check /internal/x /actuator /actuator/health "/actuator;a=b/health" /actuator/prometheus "/;x/actuator/prometheus" "/;x/internal/check" /api/unknown /; do
  expect 404 "$BASE$path"
done
echo "smoke OK"
