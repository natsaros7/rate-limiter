# Load journal

Append-only record of every load run, newest last, written by `scripts/load.sh`. Screenshots are in `img/`. Each run has an id
`<test>-<UTC timestamp>`, the `testid` tag on its k6 metrics.

## How to reproduce

```bash
COMPOSE_PROFILES=observability scripts/stack-up.sh local   # or a train folder; macOS and Colima only
scripts/load.sh breakpoint                                 # or load | stress | spike | soak | tight
K6_SCALE=0.1 JOURNAL=/tmp/check.md scripts/load.sh stress  # short harness check, kept out of this journal
```

The runs of a stage differ in how the stack is started. `load.sh` reads the difference from the running containers and records it:

| Question | Start the stack with | Run |
|---|---|---|
| Latency without the check | `CHECK=off RULES=roomy` | `load` |
| What the check adds | `RULES=roomy` | `BASELINE=<id of the run above> scripts/load.sh load` |
| Where it breaks | `RULES=roomy` | `stress`, `breakpoint` |
| Do too many requests get through? | `RULES=tight` | `tight` |
| The same with a second instance | `RULES=tight INSTANCES=2` | `tight` |

`tight` counts every client's 200s in k6 and compares them with limit × windows that fit between its first request and its last
answer (`load/expected.js`). It refuses to start on a limiter that has let requests through already.

`BASELINE` takes only a valid run without the check, at the same rate and on the same train. Add a dated note with the later
run's id under the baseline's entry, so that the two name each other.

`load.sh` does not start or stop the stack. It warms the stack up for 30 s first, with clients that no `tight` run measures. Restart it between full runs. One run at a time, with nothing else on the VM.
k6 shares the VM with the stack; the limits of every container are in `releases/compose.template.yml` and in each entry.

## Validity rules

The **knee** is the first moment, 20 s or more after the start, when k6's latency over the last 15 s passes the limit in `project.env`
(`KNEE_STAT` over `KNEE_MS`) or 100 requests have failed
or passed without a check. A run without a knee is judged over its whole length.

A run is **INVALID** when, up to one 5 s step before the knee:

- k6 dropped iterations, because then the load generator was the limit, or
- the VM's idle CPU fell under 15%, or
- k6 was OOM-killed or stopped with an error (an exit code other than 0, or 99 for a crossed limit), or
- the edge asked the limiter in a run that should go without the check, or
- in a `tight` run, k6 and the limiter disagree on how many requests were let through.

A run without a knee is also INVALID when k6 dropped any iteration. A run is **UNVERIFIED** when its evidence is missing: no Prometheus, no k6 series
or latency histograms in it, no k6 summary or overshoot result, or no VM idle samples. So is a `load` run in which requests
passed without a check, and a `tight` run shortened by `K6_SCALE`.

Invalid and unverified runs stay here, marked, and never reach the results table in `releases/README.md`. A wrong number is
corrected by a dated note under its entry, not by an edit. Such a note is the only change an old entry gets.
