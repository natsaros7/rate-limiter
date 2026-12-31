# releases — Requirements (as-built)

What the delivery and measurement tooling does today, with evidence.

| ID | Capability | Evidence |
|---|---|---|
| [REQ-REL-01] | `stack-up.sh local` builds every service from the working tree and starts the template stack; with a train folder it starts that train's pinned images. `RULES`, `INSTANCES` and `CHECK=off` change it for load runs only | `scripts/stack-up.sh:2-37` |
| [REQ-REL-02] | `stack-down.sh` stops the stack and keeps volumes | `scripts/stack-down.sh:2-5` |
| [REQ-REL-03] | Service, demo-api and edge containers have fixed CPU and memory limits, and ports bind to 127.0.0.1 | `releases/compose.template.yml:7-8`, `releases/compose.template.yml:24-25`, `releases/compose.template.yml:37-42` |
| [REQ-REL-04] | `smoke.sh` checks the limits, a hanging and a stopped limiter, and the closed paths through the edge | `scripts/smoke.sh` |
| [REQ-REL-05] | `obs-check.sh` fails when a scrape target is down or missing, Grafana is unhealthy or the dashboard set differs | `scripts/obs-check.sh:8-23` |
| [REQ-REL-06] | CI runs the build, the load script tests, the stack smoke test and the observability check on every pull request, and starts any train a pull request adds | `.github/workflows/ci.yml:29-36`, `.github/workflows/ci.yml:55-59`, `.github/workflows/ci.yml:93-102` |
| [REQ-REL-07] | A root `pom.xml` change fails the build until each service's marker is updated, so it is not left out of a release | `services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/ParentPomMarkerTest.java`, `services/limiter-service/parent-pom.sha256` |
| [REQ-REL-08] | Release steps run from an admin's machine; an image version is never overwritten; a train pins images by digest | `scripts/release.sh:2-6`, `.github/workflows/release.yml`, `scripts/cut-train.sh` |
| [REQ-REL-09] | `load.sh` warms the running stack up, runs one k6 test against it and appends one journal entry with a verdict; the knee is p95 over 50 ms, taken over 15 s. It refuses a baseline that is not comparable, and a tight run on a limiter that has counted already | `scripts/load.sh:2-5`, `project.env:8-9`, `docs/load/README.md:33-52` |
| [REQ-REL-10] | `load.sh` refuses to start while other containers run on the VM | `scripts/load.sh:29-31` |
