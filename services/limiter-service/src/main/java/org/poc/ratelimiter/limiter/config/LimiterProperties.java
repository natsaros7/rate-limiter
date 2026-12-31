package org.poc.ratelimiter.limiter.config;

import java.time.Duration;
import java.util.List;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.poc.ratelimiter.limiter.domain.RuleBook;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The limiter's settings. A bad value stops startup, and the message names the field.
 *
 * @param rules the rule set; {@link RuleBook} checks it
 * @param demoKeyCount how many demo keys are known, 0 to 99,999
 * @param proKeyCount how many of the known keys are pro, 0 to {@code demoKeyCount}
 * @param maxCounters the most counters kept in memory
 * @param sweepInterval how often ended windows are removed
 */
@ConfigurationProperties("limiter")
public record LimiterProperties(
        List<Rule> rules,
        int demoKeyCount,
        int proKeyCount,
        @DefaultValue("100000") int maxCounters,
        @DefaultValue("10s") Duration sweepInterval) {

    static final int MAX_DEMO_KEY_COUNT = 99_999;

    public LimiterProperties {
        rules = rules == null ? List.of() : List.copyOf(rules);
        if (demoKeyCount < 0 || demoKeyCount > MAX_DEMO_KEY_COUNT) {
            throw new IllegalArgumentException("limiter.demo-key-count must be between 0 and "
                    + MAX_DEMO_KEY_COUNT + ", was " + demoKeyCount);
        }
        if (proKeyCount < 0 || proKeyCount > demoKeyCount) {
            throw new IllegalArgumentException("limiter.pro-key-count must be between 0 and demo-key-count ("
                    + demoKeyCount + "), was " + proKeyCount);
        }
        new RuleBook(rules);
    }
}
