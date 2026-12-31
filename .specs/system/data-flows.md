# rate-limiter — Data Flows and Drift Register

Grounded on `7e33632`, 2026-12-31.

## 1. A request through the edge

Evidence: `edge/nginx.conf:62-125`, `scripts/smoke.sh`. Why it works this way: ADR 0002.

```mermaid
sequenceDiagram
  participant C as client
  participant E as edge (nginx)
  participant L as limiter-service
  participant A as demo-api
  C->>E: GET /api/search or POST /api/login
  E->>L: GET /internal/check (path, address, API key), 100 ms at most
  alt 204, allowed
    L-->>E: RateLimit headers
    E->>A: the request
    A-->>E: its own answer, errors included
    E-->>C: the same, with the RateLimit headers
  else 403, over the limit
    L-->>E: RateLimit headers, Retry-After
    E-->>C: 429 problem body with the same headers
  else error or no answer, search
    E->>A: the request, without a limit
    A-->>E: its own answer
    E-->>C: the same
  else error or no answer, login
    E-->>C: 503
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
| D1 | 🟡 | Hazard: a train pins the service images by digest, but its nginx is a mutable tag, so an old stage is not fully frozen | `releases/compose.template.yml:36`, `scripts/cut-train.sh` | Pin nginx by digest when the first train is cut, or accept it in ADR 0001 | 2026-12-30 |
| D2 | 🟡 | Hazard: the smoke test reads no stage, so a later version of it can fail an older train | `scripts/smoke.sh`, `scripts/stack-up.sh` | The v2 stage spec | 2026-12-30 |
