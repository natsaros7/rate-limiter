package org.poc.ratelimiter.limiter.adapter.in.web;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Counts decisions as {@code limiter_decisions_total{rule,result}}. The tag keys are only {@code rule} and
 * {@code result}; {@code application} comes from common tags. Never tag by client, key or path.
 */
@Component
public class DecisionMetrics {

    /** The rule tag when no rule applied, and the rule tag of an error with no rule resolved. */
    public static final String NO_RULE = "none";

    private static final String NAME = "limiter.decisions";

    private final MeterRegistry registry;

    public DecisionMetrics(final MeterRegistry registry) {
        this.registry = registry;
    }

    /** The outcome of one check, as the metric's {@code result} tag. */
    public enum Result {
        ALLOWED("allowed"),
        REFUSED("refused"),
        NO_RULE("no_rule"),
        ERROR("error");

        private final String tag;

        Result(final String tag) {
            this.tag = tag;
        }

        public String tag() {
            return tag;
        }
    }

    public void count(final String rule, final Result result) {
        registry.counter(NAME, "rule", rule, "result", result.tag()).increment();
    }
}
