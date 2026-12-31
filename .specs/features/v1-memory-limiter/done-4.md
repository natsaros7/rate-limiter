# Pass-list: task 4, Client lookup and configuration

Scope: `ClientResolver`, `LimiterProperties`, default rules in `application.yml`, `@EnableScheduling` and `CounterSweepIT`.
REQs: [REQ-MEM-04] [REQ-MEM-11] [REQ-MEM-12].

1. [REQ-MEM-04] `ClientResolver` has `ClientResolverTest#should_useKey_when_keyKnown`. It shows that a known `demo-NNNNN` key gives `key:<api key>` and the plan from the key number. A key numbered up to `pro-key-count` gives `pro`. A key numbered above `pro-key-count` and up to `demo-key-count` gives `free`.
2. [REQ-MEM-04] `ClientResolverTest#should_useIp_when_keyUnknown` covers each of these inputs: a missing key, a blank key, an unknown key, a very long key, a non-ASCII key, a malformed `demo-` key (wrong digit count, `demo-00000`), and a number above `demo-key-count`. Each gives `ip:<address>` and the `free` plan. The resolver never throws on any of them.
3. [REQ-MEM-04] The boundary keys get the right plans: the last pro key (`demo-01000` with the shipped values) gets `pro` and the first free key (`demo-01001`) gets `free`. The test derives the keys from the properties, or uses the shipped values, and does not hard-code a different split.
4. [REQ-MEM-04] `ClientResolverTest#should_ignoreKey_when_ruleIsPerIp`. For a rule with `per = IP` (login), a known key is ignored and the client is `ip:<address>`. The key cannot change the counter.
5. [REQ-MEM-04] [REQ-MEM-05] The resolver builds the IP identity through `ClientId`, so IPv6 /64 grouping applies. It does no DNS lookup: a host name in the address header is not resolved. A test or the code path shows this.
6. [REQ-MEM-12] `LimiterProperties` is `@ConfigurationProperties("limiter")` and binds `rules`, `demo-key-count`, `pro-key-count`, `max-counters` (default 100,000) and `sweep-interval` (default 10 s).
7. [REQ-MEM-12] `LimiterPropertiesTest` shows that startup fails, with a message naming the field, when `demo-key-count` is below 0 or above 99999.
8. [REQ-MEM-12] `LimiterPropertiesTest` shows that startup fails, with a message naming `pro-key-count`, when it is below 0 or above `demo-key-count`. The values 0 and `demo-key-count` are accepted, and so are 0 and 99999 for `demo-key-count`.
9. [REQ-MEM-12] `LimiterPropertiesTest` shows that a bad rule from the bound properties stops startup, and the message names the broken field. The cases are a non-positive limit, a non-positive window, a window that is not a whole number of seconds, and duplicate rule ids. This is done through `Rule` and `RuleBook` validation and does not duplicate it.
10. [REQ-MEM-12] [REQ-MEM-03] `application.yml` defines exactly the three default rules.
    - `search-free`: `/api/search`, plan free, counts per key or IP, 100 per 60 s.
    - `search-pro`: `/api/search`, plan pro, counts per key, 1000 per 60 s.
    - `login`: `/api/login`, no plan, counts per IP, 10 per 60 s.
    - These values build a valid `RuleBook`: `/api/search` has a rule for each plan it can meet.
11. [REQ-MEM-04] [REQ-MEM-12] `application.yml` sets `limiter.demo-key-count: 10000` and `limiter.pro-key-count: 1000`. These values pass the startup checks.
12. [REQ-MEM-11] `@EnableScheduling` is on a configuration class in the `config` package (the same package as `LimiterProperties`). It is not on an adapter or domain class, so the ArchUnit rules still pass.
13. [REQ-MEM-11] The sweep interval comes from `limiter.sweep-interval` and not from a constant that tests cannot change. This lets `CounterSweepIT` set a short interval.
14. [REQ-MEM-11] `CounterSweepIT#should_dropEndedWindow_when_onlyTheScheduleRuns` starts the Spring context with a short sweep interval and creates a counter. It waits for the window to end and then checks, without calling the sweep method, that the counter is gone. The test goes red when `@EnableScheduling` is removed.
15. [REQ-MEM-11] The IT's time control and wait do not make it flaky. It uses a bounded wait or poll with a timeout, and it does not rely on a fixed sleep that is close to the interval.
16. Scope: the diff adds nothing for `CheckService`, `CheckController`, exception mapping, metrics or edge files. These belong to tasks 5 and 6. The diff does not edit `ArchitectureTest` (task 1) or the domain and store classes from tasks 2 and 3, except for wiring that is strictly needed.
17. Gates S1 and G1 are green at the head. `ClientResolver` follows the ArchUnit rules: `application` has no import from `adapter`, and `domain` has no import from Spring.
