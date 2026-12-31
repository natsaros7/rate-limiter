package org.poc.ratelimiter.limiter.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class LimiterPropertiesTest {

    private static final List<Rule> RULES = List.of(
            new Rule("search-free", "/api/search", Plan.FREE, 100, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP),
            new Rule("search-pro", "/api/search", Plan.PRO, 1_000, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP),
            new Rule("login", "/api/login", null, 10, Duration.ofSeconds(60), Rule.Per.IP));

    private static LimiterProperties props(final int demo, final int pro) {
        return new LimiterProperties(RULES, demo, pro, 100_000, Duration.ofSeconds(10));
    }

    @Test
    void should_failNamingField_when_demoKeyCountOutOfRange() {
        assertThatThrownBy(() -> props(-1, 0)).hasMessageContaining("demo-key-count");
        assertThatThrownBy(() -> props(100_000, 0)).hasMessageContaining("demo-key-count");
    }

    @Test
    void should_acceptDemoKeyCountEdges_when_zeroOrMax() {
        assertThat(props(0, 0).demoKeyCount()).isZero();
        assertThat(props(99_999, 0).demoKeyCount()).isEqualTo(99_999);
        assertThat(props(99_999, 99_999).proKeyCount()).isEqualTo(99_999);
    }

    @Test
    void should_failNamingProKeyCount_when_outOfRange() {
        assertThatThrownBy(() -> props(10, -1)).hasMessageContaining("pro-key-count");
        assertThatThrownBy(() -> props(10, 11)).hasMessageContaining("pro-key-count");
    }

    @Test
    void should_acceptProKeyCountEdges_when_zeroOrDemoCount() {
        assertThat(props(10, 0).proKeyCount()).isZero();
        assertThat(props(10, 10).proKeyCount()).isEqualTo(10);
    }

    @Test
    void should_failNamingField_when_ruleIsBad() {
        final Map<String, String> source = Map.of(
                "limiter.demo-key-count", "10",
                "limiter.pro-key-count", "1",
                "limiter.rules[0].id", "bad",
                "limiter.rules[0].path", "/api/login",
                "limiter.rules[0].limit", "0",
                "limiter.rules[0].window", "60s",
                "limiter.rules[0].per", "IP");

        assertThatThrownBy(() -> bind(source)).hasStackTraceContaining("limit must be positive");
    }

    @Test
    void should_bindDefaults_when_optionalSettingsAbsent() {
        final Map<String, String> source = Map.of(
                "limiter.demo-key-count", "10",
                "limiter.pro-key-count", "1",
                "limiter.rules[0].id", "login",
                "limiter.rules[0].path", "/api/login",
                "limiter.rules[0].limit", "10",
                "limiter.rules[0].window", "60s",
                "limiter.rules[0].per", "IP");

        final LimiterProperties bound = bind(source);

        assertThat(bound.maxCounters()).isEqualTo(100_000);
        assertThat(bound.sweepInterval()).isEqualTo(Duration.ofSeconds(10));
        assertThat(bound.rules()).hasSize(1);
    }

    private static LimiterProperties bind(final Map<String, String> source) {
        return new Binder(new MapConfigurationPropertySource(source))
                .bind("limiter", Bindable.of(LimiterProperties.class))
                .get();
    }
}
