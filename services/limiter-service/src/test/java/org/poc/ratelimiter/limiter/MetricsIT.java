package org.poc.ratelimiter.limiter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.poc.ratelimiter.limiter.adapter.out.memory.InMemoryQuotaStore;
import org.poc.ratelimiter.limiter.application.port.out.QuotaUnavailableException;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.web.client.RestClient;

@SpringBootTest(webEnvironment = RANDOM_PORT)
@AutoConfigureMetrics // Boot disables metrics export in tests by default
class MetricsIT {

    private static final String DECISIONS = "limiter.decisions";
    private static final String STORE_FAILS_FOR = "198.51.100.20";

    @LocalServerPort
    private int port;

    @Autowired
    private MeterRegistry registry;

    @MockitoSpyBean
    private InMemoryQuotaStore store;

    @Test
    void should_exposePrometheusMetrics_when_scraped() {
        final var client = RestClient.create("http://localhost:" + port);
        client.get().uri("/actuator/health").retrieve().toBodilessEntity();

        final var response = client.get().uri("/actuator/prometheus").retrieve().toEntity(String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody())
                .contains("http_server_requests_seconds_bucket")
                .contains("tomcat_threads_busy_threads")
                .contains("application=\"limiter-service\"");
    }

    @Test
    void should_incrementOneSeriesPerOutcome_when_checked() {
        final var client = RestClient.create("http://localhost:" + port);
        doThrow(new QuotaUnavailableException("quota store is full"))
                .when(store).tryAcquire(any(), eq(ClientId.ofIp(STORE_FAILS_FOR)));

        final double allowedBefore = count("login", "allowed");
        final double refusedBefore = count("login", "refused");
        final double noRuleBefore = count("none", "no_rule");
        final double errorBefore = count("login", "error");
        final double badAddressBefore = count("none", "error");

        assertThat(check(client, "/api/login", "203.0.113.50")).isEqualTo(204);
        for (int i = 0; i < 10; i++) {
            check(client, "/api/login", "203.0.113.51");
        }
        assertThat(check(client, "/api/login", "203.0.113.51")).isEqualTo(403);
        assertThat(check(client, "/api/other", "203.0.113.52")).isEqualTo(204);
        assertThat(check(client, "/api/login", STORE_FAILS_FOR)).isEqualTo(500);
        assertThat(check(client, "/api/login", "example.com")).isEqualTo(400);

        assertThat(count("login", "allowed") - allowedBefore).isEqualTo(11.0);
        assertThat(count("login", "refused") - refusedBefore).isEqualTo(1.0);
        assertThat(count("none", "no_rule") - noRuleBefore).isEqualTo(1.0);
        assertThat(count("login", "error") - errorBefore).isEqualTo(1.0);
        assertThat(count("none", "error") - badAddressBefore).isEqualTo(1.0);
    }

    @Test
    void should_useOnlyRuleResultAndApplicationTags_when_decisionsCounted() {
        check(RestClient.create("http://localhost:" + port), "/api/login", "203.0.113.60");

        final Set<String> keys = registry.find(DECISIONS).meters().stream()
                .flatMap(meter -> meter.getId().getTags().stream())
                .map(Tag::getKey)
                .collect(Collectors.toSet());
        assertThat(keys).containsExactlyInAnyOrder("rule", "result", "application");

        final Set<String> ruleValues = registry.find(DECISIONS).meters().stream()
                .map(meter -> meter.getId().getTag("rule"))
                .collect(Collectors.toSet());
        assertThat(ruleValues).isSubsetOf("login", "search-free", "search-pro", "none");
    }

    /** The response status of one check, without RestClient turning 4xx and 5xx into exceptions. */
    private static int check(final RestClient client, final String path, final String address) {
        return client.get().uri("/internal/check")
                .headers(headers -> {
                    headers.set("X-Original-Path", path);
                    headers.set("X-Client-IP", address);
                })
                .exchange((request, response) -> response.getStatusCode().value());
    }

    private double count(final String rule, final String result) {
        final Counter counter = registry.find(DECISIONS).tags("rule", rule, "result", result).counter();
        return counter == null ? 0.0 : counter.count();
    }
}
