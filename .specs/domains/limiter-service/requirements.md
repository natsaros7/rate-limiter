# limiter-service — Requirements (as-built)

What the service does today, with evidence. It has no use case yet: those arrive with `features/v1-memory-limiter`.

| ID | Capability | Evidence |
|---|---|---|
| [REQ-LIM-01] | The service starts without any other component and reports health, with liveness and readiness probes | `services/limiter-service/src/main/resources/application.yml:25-29`, `services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/LimiterServiceApplicationIT.java` |
| [REQ-LIM-02] | It exports HTTP latency histograms and Tomcat thread gauges for Prometheus, tagged with the application name | `services/limiter-service/src/main/resources/application.yml:10-24`, `services/limiter-service/src/test/java/org/poc/ratelimiter/limiter/MetricsIT.java` |
| [REQ-LIM-03] | Errors are answered as ProblemDetail | `services/limiter-service/src/main/resources/application.yml:4-6`, `scripts/smoke.sh:9-10` |
