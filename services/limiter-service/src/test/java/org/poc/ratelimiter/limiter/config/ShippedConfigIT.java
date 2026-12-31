package org.poc.ratelimiter.limiter.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class ShippedConfigIT {

    @Autowired
    private LimiterProperties properties;

    @Test
    void should_bindExactlyTheDefaultRules_when_shippedConfigLoads() {
        assertThat(properties.demoKeyCount()).isEqualTo(10_000);
        assertThat(properties.proKeyCount()).isEqualTo(1_000);
        assertThat(properties.rules()).containsExactly(
                new Rule("search-free", "/api/search", Plan.FREE, 100, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP),
                new Rule("search-pro", "/api/search", Plan.PRO, 1_000, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP),
                new Rule("login", "/api/login", null, 10, Duration.ofSeconds(60), Rule.Per.IP));
    }
}
