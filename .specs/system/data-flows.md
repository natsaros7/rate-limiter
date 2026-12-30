# rate-limiter — Data Flows and Drift Register

Grounded on `e788806`, 2026-12-30.

## 1. A request through the edge (skeleton)

v1 replaces this flow with the check in ADR 0002. Evidence: `edge/nginx.conf:19-30`, `scripts/smoke.sh:9-16`.

```mermaid
sequenceDiagram
  participant C as client
  participant E as edge (nginx)
  participant L as limiter-service
  C->>E: GET /path
  alt first path segment is internal or actuator
    E-->>C: 404 (not proxied)
  else any other path
    E->>L: proxy (keepalive)
    L-->>E: 404 ProblemDetail (no use case yet)
    E-->>C: 404
  end
```

## 2. Release

Every step is run by an admin; workflows only build (ADR 0004). Evidence: `scripts/release.sh:3-5`, `.github/workflows/release.yml`.

```mermaid
sequenceDiagram
  participant N as maintainer
  participant S as scripts/release.sh
  participant GH as GitHub
  participant W as release.yml
  participant R as GHCR
  N->>S: pr
  S->>GH: version pull request (release-please)
  N->>GH: merge
  N->>S: tag
  S->>GH: tag and GitHub release per service
  GH->>W: tag pushed
  W->>R: image, refused if the version exists
  N->>S: train
  S->>GH: train pull request, images pinned by digest
  GH->>GH: CI starts that train and smoke-tests it
```

## Drift Register

Where docs, code and the people you asked disagree. Severity: 🔴 material (fix or decide) · 🟡 doc staleness · 🟢 informational.
Resolved rows stay, marked **RESOLVED YYYY-MM-DD**.

| # | Sev | Drift | Ground truth | Source to fix | Logged |
|---|---|---|---|---|---|
| D1 | 🟡 | Hazard: a train pins the service images by digest, but its nginx is a mutable tag, so an old stage is not fully frozen | `releases/compose.template.yml:19`, `scripts/cut-train.sh` | Pin nginx by digest when the first train is cut, or accept it in ADR 0001 | 2026-12-30 |
| D2 | 🟡 | Hazard: the smoke test reads no stage, so a later version of it can fail an older train | `scripts/smoke.sh:1-17`, `scripts/stack-up.sh` | The v2 stage spec | 2026-12-30 |
