package org.poc.ratelimiter.limiter.domain;

import java.time.Instant;

/**
 * One client's counter for one rule.
 *
 * @param count requests allowed so far in this window
 * @param endsAt the first instant that is no longer inside the window
 */
public record WindowState(int count, Instant endsAt) {

    public WindowState {
        if (count < 0) {
            throw new IllegalArgumentException("count must not be negative, was " + count);
        }
        if (endsAt == null) {
            throw new IllegalArgumentException("endsAt must be set");
        }
    }
}
