package org.poc.ratelimiter.limiter.domain;

import java.time.Duration;

/**
 * The answer for one request.
 *
 * @param available requests left in the window after this one; 0 when refused
 * @param resetAfter time left until the window ends
 */
public record Decision(boolean allowed, int available, Duration resetAfter) {

    public Decision {
        if (available < 0) {
            throw new IllegalArgumentException("available must not be negative, was " + available);
        }
        if (resetAfter == null || resetAfter.isNegative()) {
            throw new IllegalArgumentException("resetAfter must not be negative, was " + resetAfter);
        }
    }
}
