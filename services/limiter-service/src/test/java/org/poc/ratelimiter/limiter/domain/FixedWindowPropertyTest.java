package org.poc.ratelimiter.limiter.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.Size;

class FixedWindowPropertyTest {

    private static final Instant START = Instant.parse("2026-12-30T10:00:00Z");

    @Property
    void should_neverAllowMoreThanLimit_when_arrivalsAreOrdered(
            @ForAll @IntRange(min = 1, max = 50) final int limit,
            @ForAll @IntRange(min = 1, max = 60) final int windowSeconds,
            @ForAll @Size(min = 1, max = 400) final List<@LongRange(min = 0, max = 1_000) Long> gapsMillis) {
        final Rule rule = new Rule("property", "/property", null, limit,
                Duration.ofSeconds(windowSeconds), Rule.Per.IP);
        final Map<Instant, Integer> allowedByWindowEnd = new HashMap<>();
        Instant now = START;
        WindowState state = null;

        for (final long gap : gapsMillis) {
            now = now.plusMillis(gap);
            final FixedWindow.Step step = FixedWindow.step(state, rule, now);
            state = step.state();
            if (step.decision().allowed()) {
                allowedByWindowEnd.merge(state.endsAt(), 1, Integer::sum);
            }
        }

        assertThat(allowedByWindowEnd.values()).allSatisfy(allowed -> assertThat(allowed).isLessThanOrEqualTo(limit));
    }
}
