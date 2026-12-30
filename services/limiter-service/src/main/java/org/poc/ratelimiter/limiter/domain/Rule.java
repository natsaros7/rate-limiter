package org.poc.ratelimiter.limiter.domain;

import java.time.Duration;

/**
 * At most {@code limit} requests per {@code window} for the clients that {@code per} selects.
 *
 * @param plan the plan this rule is for, or {@code null} when the rule ignores plans
 */
public record Rule(String id, String path, Plan plan, int limit, Duration window, Per per) {

    /** Which clients a rule counts: a known API key, else the IP address, or the IP address always. */
    public enum Per {
        KEY_OR_IP,
        IP
    }

    public Rule {
        requireText(id, "id");
        requireText(path, "path");
        if (per == null) {
            throw new IllegalArgumentException("per must be set (rule " + id + ")");
        }
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive, was " + limit + " (rule " + id + ")");
        }
        if (window == null || !window.isPositive()) {
            throw new IllegalArgumentException("window must be positive, was " + window + " (rule " + id + ")");
        }
        if (window.getNano() != 0) {
            throw new IllegalArgumentException("window must be a whole number of seconds, was " + window
                    + " (rule " + id + ")");
        }
    }

    private static void requireText(final String value, final String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
