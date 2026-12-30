# Load journal

Append-only record of every load run, newest last, written by `scripts/load.sh`. Screenshots are in `img/`. Each run has an id
`<test>-<UTC timestamp>`, the `testid` tag on its k6 metrics.

## How to reproduce

```bash
COMPOSE_PROFILES=observability scripts/stack-up.sh local   # or a train folder; macOS and Colima only
scripts/load.sh breakpoint                                 # or load | stress | spike | soak
K6_SCALE=0.1 JOURNAL=/tmp/check.md scripts/load.sh stress  # short harness check, kept out of this journal
```

`load.sh` does not start or stop the stack. Restart it between full runs. One run at a time, with nothing else on the VM.
k6 shares the VM with the stack; the limits of every container are in `releases/compose.template.yml` and in each entry.

## Validity rules

The **knee** is the first moment, 20 s or more after the start, when k6's latency passes the limit in `project.env`
(`KNEE_STAT` over `KNEE_MS`) or 100 requests have failed. A run without a knee is judged over its whole length.

A run is **INVALID** when, up to one 5 s step before the knee:

- k6 dropped iterations, because then the load generator was the limit, or
- the VM's idle CPU fell under 15%, or
- k6 was OOM-killed or stopped with an error (an exit code other than 0, or 99 for a crossed limit).

A run without a knee is also INVALID when k6 dropped any iteration. A run is **UNVERIFIED** when its evidence is missing: no Prometheus, no k6 series in it, no k6 summary, or no VM idle samples.

Invalid and unverified runs stay here, marked, and never reach the results table in `releases/README.md`. A wrong number is
corrected by a dated note under its entry, not by an edit.
