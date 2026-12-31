#!/usr/bin/env bash
# macOS and Colima only. Usage: [K6_SCALE=0.1] [K6_CPUS=4] [TARGET_RPS=n] [NOTE=text] [COLIMA_PROFILE=factory] [BASELINE=<run id>] load.sh load|stress|breakpoint|spike|soak|tight
# Runs k6 against the stack that is already up (does not start or stop it), takes Grafana screenshots
# and appends one entry to docs/load/README.md. BASELINE adds the latency difference to that earlier run.
# `tight` compares what got through with the most allowed; start its stack with RULES=tight.
# Needs COMPOSE_PROFILES=observability up for evidence.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
TEST=${1:?usage: load.sh load|stress|breakpoint|spike|soak|tight}
case $TEST in load|stress|breakpoint|spike|soak) SCRIPT=main.js ;; tight) SCRIPT=tight.js ;; *) echo "unknown test $TEST" >&2; exit 2 ;; esac
K6_IMAGE=${K6_IMAGE:-grafana/k6:2.4.0}
K6_CPUS=${K6_CPUS:-4}
# --cpus 0 would mean no limit, so a k6 limit must be above zero.
[[ $K6_CPUS =~ ^([1-9][0-9]*(\.[0-9]+)?|0\.[0-9]*[1-9][0-9]*)$ ]] || { echo "K6_CPUS must be a number above 0, got: $K6_CPUS" >&2; exit 2; }
# the docker calls and the VM idle samples must look at the same VM
COLIMA_PROFILE=${COLIMA_PROFILE:-factory}
export DOCKER_HOST="unix://$HOME/.colima/$COLIMA_PROFILE/docker.sock"
PROM=${PROM:-http://localhost:$PROM_PORT}
GRAFANA=${GRAFANA:-http://localhost:$GRAFANA_PORT}
JOURNAL=${JOURNAL:-$ROOT/docs/load/README.md}
IMG=$(dirname "$JOURNAL")/img # beside the journal, so its links work
RESULTS=$ROOT/load/results
TESTID=$TEST-$(date -u +%Y%m%d-%H%M%S)
NOTE=${NOTE:-}
mkdir -p "$RESULTS" "$IMG"

compose() { docker compose -p "$PROJECT" "$@"; }
compose ps -q edge | grep -q . || { echo "stack is not up: run scripts/stack-up.sh local first" >&2; exit 1; }
# another container on the VM would skew this run, and this run would skew it
OTHERS=$(docker ps --format '{{.Names}}' | grep -v "^$PROJECT-" | tr '\n' ' ' || true)
[[ -z $OTHERS ]] || fail "other containers are running on the VM: $OTHERS"
# the system under test: every container of the stack except the observability profile, such as edge-1 or limiter-service-2
SUT=$(compose ps --format '{{.Service}} {{.Name}}' | grep -vE '^(prometheus|grafana|cadvisor) ' | sed "s/^[^ ]* $PROJECT-//" | sort)
JVMS=$(services)
mounted() { docker inspect -f '{{range .Mounts}}{{.Source}}{{"\n"}}{{end}}' "$PROJECT-$1" | grep -oE "$2" || true; }
RULE_SET=$(mounted limiter-service-1 'rules-[a-z]+\.yml$' | sed -E 's/rules-(.*)\.yml/\1/'); RULE_SET=${RULE_SET:-released}
INSTANCES=$(grep -c '^limiter-service-' <<<"$SUT" || true)
CHECK=on; [[ -n $(mounted edge-1 'no-check\.conf$') ]] && { CHECK=off; INSTANCES='n/a (never asked)'; }
TRAIN=$(docker inspect "$PROJECT-edge-1" --format '{{index .Config.Labels "com.docker.compose.project.config_files"}}')
TRAIN=${TRAIN%%,*} # the first file; the overrides of load/ come after it
case $TRAIN in *compose.template.yml) DIRTY=$(git -C "$ROOT" status --porcelain -- . ':!docs/load'); TRAIN="local @ $(git -C "$ROOT" rev-parse --short HEAD)${DIRTY:+-dirty}" ;; *) TRAIN=$(basename "$(dirname "$TRAIN")") ;; esac
# what a later run needs to know before it compares itself with this one
SETUP="warmed up, rate ${TARGET_RPS:-500}, scale ${K6_SCALE:-1}, k6 $K6_IMAGE on $K6_CPUS CPU, train $TRAIN"
if [[ -n ${BASELINE:-} ]]; then
  [[ $CHECK == on && $BASELINE == "$TEST"-* ]] || fail "BASELINE compares a $TEST run with the check on against an earlier $TEST run with it off"
  # refusals skip demo-api and are fast, so any other rule set would hide the cost
  [[ $RULE_SET == roomy && $INSTANCES == 1 ]] || fail "a run against a baseline needs RULES=roomy and one instance, found $RULE_SET and $INSTANCES"
  [[ $(cat "$RESULTS/$BASELINE.meta" 2>/dev/null) == "valid, check off, $SETUP" ]] \
    || fail "$BASELINE cannot be the baseline: needed 'valid, check off, $SETUP', found '$(cat "$RESULTS/$BASELINE.meta" 2>/dev/null || echo nothing)'"
fi
OBS=0; curl -sf --max-time 3 "$PROM/-/ready" >/dev/null && OBS=1
[[ $OBS == 1 ]] || echo "WARN: Prometheus not reachable, run has no metrics or screenshots" >&2

# --- VM idle sampler (validity rule: idle must stay >= 15%) ---
IDLE=$(mktemp)
( while :; do
    i=$(colima ssh -p "$COLIMA_PROFILE" -- top -bn2 -d1 2>/dev/null | grep '^%Cpu' | tail -1 | sed -E 's/.* ([0-9.]+) id.*/\1/') || true
    [[ -n ${i:-} ]] && echo "$(date +%s) $i" >> "$IDLE"
    sleep 3
  done ) & SAMPLER=$!
trap 'kill $SAMPLER 2>/dev/null || true; rm -f "$IDLE"; docker rm -f "k6-$TESTID" >/dev/null 2>&1 || true' EXIT

K6_OUT=()
[[ $OBS == 1 ]] && K6_OUT=(-o experimental-prometheus-rw)
restarts() { for c in $SUT; do echo "$c $(docker inspect -f '{{.RestartCount}}' "$PROJECT-$c")"; done; }
# read from every instance itself: Prometheus only estimates an increase, and this one must match k6 exactly
limiter_allowed() {
  local c ip out sum=0
  for c in $SUT; do
    [[ $c == limiter-service-* ]] || continue
    ip=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$PROJECT-$c")
    out=$(docker exec "$PROJECT-edge-1" wget -qO- "http://$ip:8080/actuator/prometheus") || { echo n/a; return; }
    sum=$(awk -v s="$sum" '/^limiter_decisions_total\{.*result="allowed"/ {s += $NF} END {printf "%.0f", s}' <<<"$out")
  done
  echo "$sum"
}

ALLOWED_BEFORE=$(limiter_allowed)
# a window opened before the run would add its rest to a client's count, and look like an overshoot
[[ $TEST != tight || $ALLOWED_BEFORE == 0 ]] || fail "the limiter has let $ALLOWED_BEFORE requests through already: restart the stack before a tight run"

# a JVM that has just started answers its first checks too slowly, and the edge lets those requests pass unlimited
echo "== warm-up"
docker run --rm --name "k6-$TESTID" --cpus "$K6_CPUS" --memory 2g --network "${PROJECT}_default" -v "$ROOT/load:/load:ro" \
  -e TEST=warmup "$K6_IMAGE" run --quiet --summary-mode=disabled /load/main.js || fail "the warm-up failed"
ALLOWED_BEFORE=$(limiter_allowed)
BEFORE=$(restarts)
START=$(date +%s)
echo "== $TESTID (k6 $K6_IMAGE, $K6_CPUS cpu, 2 GiB)"
K6_RC=0
docker run --name "k6-$TESTID" --cpus "$K6_CPUS" --memory 2g -e GOMEMLIMIT=1500MiB --network "${PROJECT}_default" \
  -v "$ROOT/load:/load:ro" \
  -e BASE_URL=http://edge:80 -e TEST="$TEST" -e K6_SCALE="${K6_SCALE:-1}" -e TARGET_RPS="${TARGET_RPS:-500}" \
  -e KNEE_STAT="$KNEE_STAT" -e KNEE_MS="$KNEE_MS" \
  -e K6_PROMETHEUS_RW_SERVER_URL=http://prometheus:9090/api/v1/write -e K6_FEATURES=native-histograms \
  "$K6_IMAGE" run --quiet ${K6_OUT[@]+"${K6_OUT[@]}"} --tag "testid=$TESTID" \
  --summary-export /tmp/summary.json "/load/$SCRIPT" || K6_RC=$?
# copied out, not written to a mount: Colima can mount the home folder read-only
docker cp -q "k6-$TESTID:/tmp/summary.json" "$RESULTS/$TESTID.json" || echo "WARN: k6 left no summary" >&2
if [[ $TEST == tight ]]; then
  docker cp -q "k6-$TESTID:/tmp/overshoot.json" "$RESULTS/$TESTID-overshoot.json" || echo "WARN: k6 left no overshoot result" >&2
fi
docker rm -f "k6-$TESTID" >/dev/null 2>&1 || true
# 125 is docker run itself failing (bad flag, more CPUs than the VM): k6 never ran, so no journal entry.
(( K6_RC == 125 )) && { echo "docker run failed before k6 started (exit 125); nothing journaled" >&2; exit 1; }
END=$(date +%s)
AFTER=$(restarts)
ALLOWED_AFTER=$(limiter_allowed)
# "limiter-service-1 +1 (out of memory)" for every container that restarted during the run; empty when none did.
# Out of memory comes from the events: a container's own OOMKilled flag is cleared when it starts again.
# Passed through the environment, because the Mac's awk refuses a -v value with two lines, as after two kills.
OOM=$(docker events --since "$START" --until "$END" --filter event=oom --format '{{.Actor.Attributes.name}}')
RESTARTED=$(join <(echo "$BEFORE") <(echo "$AFTER") | OOM="$OOM" awk -v p="$PROJECT-" '
  $3>$2 {printf "%s%s +%d%s", s, $1, $3-$2, (index("\n" ENVIRON["OOM"] "\n", "\n" p $1 "\n") ? " (out of memory)" : ""); s=", "}')
sleep 20 # last scrapes and remote-write batch land in Prometheus
kill $SAMPLER 2>/dev/null || true

# --- helpers ---
q() { # instant query at time $2 (default END); prints the first value or n/a
  curl -sG "$PROM/api/v1/query" --data-urlencode "query=$1" --data-urlencode "time=${2:-$END}" \
    | jq -r '.data.result[0].value[1] // "n/a"'; }
qr() { # range series as "ts value" lines
  curl -sG "$PROM/api/v1/query_range" --data-urlencode "query=$1" --data-urlencode "start=$START" \
    --data-urlencode "end=$((END+20))" --data-urlencode step=5 | jq -r '.data.result[0].values[]? | "\(.[0]|floor) \(.[1])"'; }
num() { awk -v x="${1:-n/a}" -v k="${2:-1}" 'BEGIN{ if (x ~ /^-?[0-9.eE+-]+$/) printf "%.2f", x*k; else print "n/a" }'; }
sj() { jq -r "$1" "$RESULTS/$TESTID.json" 2>/dev/null || echo n/a; }
RATE="sum(rate(k6_http_reqs_total{testid=\"$TESTID\"}[30s]))"
cpu() { echo "sum(rate(container_cpu_usage_seconds_total{name=\"$PROJECT-$1\"}[30s]))"; }
# last_over_time, not a bare selector: a container's series stays visible for 5 min after its restart or removal
# k6's latency over the last 15 s, in seconds: k6_latency p50|p95|p99. k6's own p95 series would not do: each value covers the
# whole run so far, so in a ramp it rises late and the knee looks later than it is. Histogram buckets are about 9% wide.
k6_latency() { echo "histogram_quantile(0.${1#p}, sum(rate(k6_http_req_duration_seconds{testid=\"$TESTID\"}[15s])))"; }
mem() { echo "max(last_over_time(container_memory_working_set_bytes{name=\"$PROJECT-$1\"}[15s]))"; }

# --- knee: first moment (20 s after start) where the k6 latency passes KNEE_MS or 100 requests have failed (a container
# killed under load shows as 502s before the latency moves) or passed without a check (the same for the limiter); without one, evidence is taken at the highest achieved rate
KNEE=none; T=$END
if [[ $OBS == 1 ]]; then
  KNEE=$({ qr "$(k6_latency "$KNEE_STAT")" | awk -v ms="$KNEE_MS" '$2*1000>ms {print $1}'
           qr "sum(k6_http_reqs_total{testid=\"$TESTID\",expected_response=\"false\"})" | awk '$2>=100 {print $1}'
           [[ $CHECK == off ]] || qr "sum(k6_unchecked_total{testid=\"$TESTID\"})" | awk '$2>=100 {print $1}'
         } | awk -v s=$((START+20)) '$1>=s' | sort -n | head -1)
  KNEE=${KNEE:-none}
  if [[ $KNEE != none ]]; then T=$KNEE; [[ -n $RESTARTED ]] && T=$((KNEE-10)) # after a restart the knee instant shows the new, idle container
  else T=$(qr "$RATE" | sort -k2 -g | tail -1 | cut -d' ' -f1); T=${T:-$END}; fi
fi
# drops in the sample step of the knee itself are a symptom (k6 waits on a dying service), so validity looks one step earlier
[[ $KNEE == none ]] && VAL_END=$END || VAL_END=$((KNEE-5))

# --- validity ---
DROPPED_PRE=n/a; [[ $OBS == 1 ]] && DROPPED_PRE=$(q "max(k6_dropped_iterations_total{testid=\"$TESTID\"})" "$VAL_END")
MIN_IDLE=$(awk -v s="$START" -v e="$VAL_END" '$1>=s && $1<=e {if (m==""||$2<m) m=$2} END{print (m==""?"n/a":m)}' "$IDLE")
REASONS=(); UNVERIFIED=()
[[ $OBS == 1 ]] || UNVERIFIED+=("Prometheus was not reachable")
if [[ $DROPPED_PRE == n/a ]]; then
  # k6 only writes the series once something was dropped: absent is 0 when the run's other k6 series are there, else remote-write failed
  [[ $OBS == 1 && $(q "count(k6_http_reqs_total{testid=\"$TESTID\"})" "$VAL_END") == n/a ]] && UNVERIFIED+=("no k6 series for this testid in Prometheus (remote-write failed?)")
  DROPPED_PRE=0
fi
# without them there is no knee to find, which must not read as "stayed fast"
[[ $OBS == 1 && $(q "count(k6_http_req_duration_seconds{testid=\"$TESTID\"})" "$VAL_END") == n/a ]] && UNVERIFIED+=("no k6 latency histograms in Prometheus")
[[ $MIN_IDLE == n/a ]] && UNVERIFIED+=("no Colima VM idle samples (colima ssh top failed)")
awk -v d="$DROPPED_PRE" 'BEGIN{exit !(d>0)}' && REASONS+=("k6 dropped $(num "$DROPPED_PRE") iterations before the knee")
[[ $MIN_IDLE != n/a ]] && awk -v i="$MIN_IDLE" 'BEGIN{exit !(i<15)}' && REASONS+=("Colima VM idle fell to ${MIN_IDLE}% (< 15%) before the knee")
jq -e .metrics.http_reqs "$RESULTS/$TESTID.json" >/dev/null 2>&1 || UNVERIFIED+=("no k6 summary")
DROP=$(sj '.metrics.dropped_iterations.count // 0')
[[ $KNEE == none && $DROP =~ ^[1-9] ]] && REASONS+=("k6 summary reports $DROP dropped iterations and no knee was found")
[[ $K6_RC == 137 ]] && REASONS+=("k6 was OOM-killed")
[[ $K6_RC != 0 && $K6_RC != 99 && $K6_RC != 137 ]] && REASONS+=("k6 exit code $K6_RC")
# a counter k6 never touched is missing from its summary, which means 0
count() { sj ".metrics.$1.count // 0"; }
LET_THROUGH=$(count let_through); REFUSED=$(count refused); UNCHECKED=$(count unchecked)
# a restarted limiter has forgotten its count
ALLOWED=n/a; [[ -z $RESTARTED && $ALLOWED_BEFORE$ALLOWED_AFTER =~ ^[0-9]+$ ]] && ALLOWED=$((ALLOWED_AFTER-ALLOWED_BEFORE))
# the edge lets a search pass when its check fails. Past the knee of a ramp that is expected; in a cost run it hides the cost
[[ $TEST == load && $CHECK == on && $UNCHECKED != 0 ]] && UNVERIFIED+=("$UNCHECKED requests passed without a check, so the latency leaves theirs out")
[[ $CHECK == off && $UNCHECKED != "$LET_THROUGH" ]] && REASONS+=("the edge still asked the limiter")
if [[ $TEST == tight ]]; then
  [[ ${K6_SCALE:-1} == 1 ]] || UNVERIFIED+=("K6_SCALE=$K6_SCALE is too short to reach the limits")
  jq -e .worst "$RESULTS/$TESTID-overshoot.json" >/dev/null 2>&1 || UNVERIFIED+=("no overshoot result")
  # otherwise the count of one of the two is wrong, and nobody knows whose
  [[ $ALLOWED == "$LET_THROUGH" ]] || REASONS+=("k6 saw $LET_THROUGH requests let through, the limiter counted $ALLOWED")
fi
if (( ${#REASONS[@]} )); then VERDICT="INVALID: $(IFS=';'; echo "${REASONS[*]}")"
elif (( ${#UNVERIFIED[@]} )); then VERDICT="UNVERIFIED: $(IFS=';'; echo "${UNVERIFIED[*]}")"
else VERDICT="valid"; fi
echo "${VERDICT%%:*}, check $CHECK, $SETUP" > "$RESULTS/$TESTID.meta"

# --- screenshots (a failure must not lose the journal entry) ---
SNAP="**Screenshots:** [overview](img/$TESTID-overview.png), [k6](img/$TESTID-k6.png)"
RANGE="from=$(( (START-30)*1000 ))&to=$(( (END+30)*1000 ))"
if [[ $OBS == 1 ]]; then
  "$ROOT/scripts/grafana-snap.sh" $(( (START-30)*1000 )) $(( (END+30)*1000 )) "$TESTID" "$IMG" \
    || { SNAP="**Note:** screenshots failed (the run data is in Prometheus)"; echo "WARN: screenshots failed" >&2; }
fi

# --- journal entry ---
first() { # <label> <expr> <threshold>: when the series first reaches the threshold, and the achieved rate then
  local t; t=$(qr "$2" | awk -v s=$((START+20)) -v th="$3" '$1>=s && $2>=th {print $1; exit}')
  if [[ -z $t ]]; then echo "    - $1: not reached"; else
    echo "    - $1: $(date -u -r "$t" '+%H:%M:%S') UTC at about $(num "$(q "$RATE" "$t")") req/s"; fi; }
# the subquery samples on its own 5 s grid and can miss the value at T, so the peak is the higher of the two
peak() { num "$( { q "max_over_time(($1)[$((T-START))s:5s])" "$T"; q "$1" "$T"; } | sort -g | tail -1)" "${2:-1}"; }
at() { num "$(q "$1" "$T")" "${2:-1}"; }
latency() { local m sep=""; for m in p50 p95 p99; do printf '%s%s %s ms' "$sep" "$m" "$(num "$(q "$(k6_latency "$m")" "$T")" 1000)"; sep=", "; done; }
# a whole stress step: the last histogram of a series covers all of its requests
step_latency() {
  local m sep=""
  for m in p50 p95 p99; do
    printf '%s%s %s ms' "$sep" "$m" "$(num "$(q "histogram_quantile(0.${m#p}, sum(last_over_time(k6_http_req_duration_seconds{testid=\"$TESTID\",step=\"$1\",expected_response=\"true\"}[$((END-START+30))s])))" "$((END+20))")" 1000)"; sep=", "
  done; }
container_table() {
  echo "  | Container | Limits | CPU at the moment / peak | Memory at the moment / peak (MiB) |"
  echo "  |---|---|---|---|"
  local c lim
  for c in $SUT; do
    lim=$(docker inspect "$PROJECT-$c" --format '{{.HostConfig.NanoCpus}} {{.HostConfig.Memory}}' | awk '{printf "%s CPU, %d MiB", $1/1e9, $2/1048576}')
    echo "  | $c | $lim | $(at "$(cpu "$c")") / $(peak "$(cpu "$c")") | $(at "$(mem "$c")" 9.5367431640625e-7) / $(peak "$(mem "$c")" 9.5367431640625e-7) |"
  done; }
first_reached() {
  local c n m
  for c in $SUT; do
    read -r n m <<<"$(docker inspect "$PROJECT-$c" --format '{{.HostConfig.NanoCpus}} {{.HostConfig.Memory}}')"
    (( n > 0 )) && first "$c CPU at 90% of its limit" "$(cpu "$c")" "$(awk -v n="$n" 'BEGIN{print n*0.9/1e9}')"
    (( m > 0 )) && first "$c memory at 94% of its limit" "$(mem "$c")" "$(awk -v m="$m" 'BEGIN{printf "%d", m*0.94}')"
  done
  for c in $JVMS; do
    first "$c Tomcat busy threads at 180 of 200" "max(tomcat_threads_busy_threads{application=\"$c\"})" 180
  done
  first "k6 dropped iterations above 0" "max(k6_dropped_iterations_total{testid=\"$TESTID\"})" 1; }
share() { awk -v r="$1" -v l="$LET_THROUGH" 'BEGIN {if (r+l > 0) printf "%.2f", 100*r/(r+l); else print "n/a"}'; }
added() { jq -rn --arg m "$1" --slurpfile a "$RESULTS/$BASELINE.json" --slurpfile b "$RESULTS/$TESTID.json" \
  '($b[0].metrics.http_req_duration[$m] - $a[0].metrics.http_req_duration[$m]) * 100 | round / 100 | if . >= 0 then "+\(.)" else tostring end' 2>/dev/null || echo n/a; }
ERR=$(sj '.metrics.http_req_failed.value // .metrics.http_req_failed.rate')
{
cat <<ENTRY

## $TESTID

- **Date (UTC):** $(date -u -r "$START" '+%Y-%m-%d %H:%M:%S') to $(date -u -r "$END" '+%H:%M:%S'); train: $TRAIN; test: \`$TEST\`${K6_SCALE:+ (K6_SCALE=$K6_SCALE)}
- **Verdict:** $VERDICT
- **VM and images:** Colima \`$COLIMA_PROFILE\` $(colima list | awk -v p="$COLIMA_PROFILE" '$1==p {print $4" CPU, "$5" RAM, "$3}'); k6 $K6_CPUS CPU, 2 GiB; $(compose ps --format '{{.Service}}={{.Image}}' | grep -vE '^(prometheus|grafana|cadvisor)=' | sort -u | tr '\n' ' ')
- **k6 summary:** achieved $(num "$(sj '.metrics.http_reqs.rate')") req/s (whole run), p50 $(num "$(sj '.metrics.http_req_duration.med')") ms, p95 $(num "$(sj '.metrics.http_req_duration["p(95)"]')") ms, p99 $(num "$(sj '.metrics.http_req_duration["p(99)"]')") ms, errors $(num "$ERR" 100)%, dropped iterations $DROP, k6 exit code $K6_RC
- **Limiter:** check $CHECK, rule set \`$RULE_SET\`, instances $INSTANCES; let through $LET_THROUGH, refused $REFUSED ($(share "$REFUSED")%), let through without a check $UNCHECKED; the limiter counted $ALLOWED allowed
- **Before the knee:** lowest VM idle ${MIN_IDLE}%, dropped iterations $(num "$DROPPED_PRE")
- **Container restarts during the run:** ${RESTARTED:-none}
ENTRY
if [[ $TEST == tight ]]; then
  jq -r '"- **Overshoot:** \(.clientsOver) of \(.clients) clients got more than the most allowed; the worst, `\(.worst.client)`, got \(.worst.allowed) of at most \(.worst.max) (\(.worst.ratio * 100 | round / 100) times)"' \
    "$RESULTS/$TESTID-overshoot.json" 2>/dev/null || echo "- **Overshoot:** n/a"
fi
[[ -n ${BASELINE:-} ]] && echo "- **Against \`$BASELINE\`:** p50 $(added med) ms, p95 $(added 'p(95)') ms, p99 $(added 'p(99)') ms"
[[ -n $NOTE ]] && echo "- **Note:** $NOTE"
if [[ $OBS == 1 ]]; then
cat <<ENTRY
- **Evidence at $([[ $KNEE == none ]] && echo "the peak rate (no knee: $KNEE_STAT stayed under $KNEE_MS ms)" || echo "the knee (first $KNEE_STAT over $KNEE_MS ms or 100 requests failed or passed without a check; 10 s earlier if a container restarted)"), $(date -u -r "$T" '+%H:%M:%S') UTC, 30 s rates, latency over 15 s:**
  - achieved $(at "$RATE") req/s, target $(at "max(k6_target_rps{testid=\"$TESTID\"})"); k6 $(latency)

$(container_table)

$(for c in $JVMS; do echo "  - $c: Tomcat busy $(at "max(tomcat_threads_busy_threads{application=\"$c\"})"), peak $(peak "max(tomcat_threads_busy_threads{application=\"$c\"})")"; done)
  - edge log lines \`Address not available\` (source ports exhausted): $(docker logs "$PROJECT-edge-1" --since "$START" 2>&1 | grep -c 'Address not available' || true)
  - **first reached** (5 s resolution):
$(first_reached)
$(if [[ $TEST == stress ]]; then echo "  - **per step** (all answered requests of the step):"; for st in 200 500 1000 2000 4000 8000; do echo "    - $st req/s: $(step_latency "$st")"; done; fi)
- $SNAP
- **Grafana:** \`$GRAFANA/d/overview?orgId=1&$RANGE\` (k6 dashboard: \`/d/k6\` with \`var-testid=$TESTID\`)
ENTRY
fi
} >> "$JOURNAL"
echo "journal entry appended: $TESTID ($VERDICT)"
echo "Grafana: $GRAFANA/d/overview?orgId=1&$RANGE"
