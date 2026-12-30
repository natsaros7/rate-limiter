# 0003. A client is a known API key, otherwise an IP address

- Status: Accepted
- Date: 2026-12-30

## Context

A limit is only as good as the identity it counts. Everything a caller sends can be changed by the caller: the API key
header, `X-Forwarded-For`, and any header the edge passes on. This POC has no accounts, but the load tests need thousands of clients.

## Options

| Option | Why it lost or won |
|---|---|
| Count per API key as sent | A caller who sends a new random key each time is never limited, and each key costs memory. Rejected. |
| Count per IP address only | Cannot be faked behind the edge, but everyone behind one company address shares a limit, and plans are impossible. Rejected as the only identity. |
| Refuse unknown keys with 401 | That is authentication, which is not a goal here. Rejected. |
| Known key, otherwise IP address | Keys give plans, and unknown keys gain nothing. Chosen. |

## Decision

- `/api/search` counts per known key under the key's plan. A missing or unknown key counts per IP address under the free plan.
- `/api/login` always counts per IP address: a caller guessing passwords must not get more tries by changing the key.
- Known keys are a configured demo range, not a user store.
- The edge overwrites `X-Client-IP` with the address of the connection. `X-Forwarded-For` from outside is never read.
- An IPv6 client counts per /64 block, because one subscriber usually controls the whole block. IPv4 counts per address.
- The edge sends the normalised path, so `/api//search` cannot dodge the rule.

## Consequences

- Unknown keys behind one address share its counter with keyless callers.
- Many people behind one address share the login limit. That is the price of protecting login without accounts.
- Behind another proxy or load balancer the edge would see that proxy's address for everyone. The trusted proxy would then
  have to be configured in nginx (`set_real_ip_from`). Not needed on one machine.
- Load tests come from one address, so per-IP rules are proven by integration and smoke tests, not under load.
