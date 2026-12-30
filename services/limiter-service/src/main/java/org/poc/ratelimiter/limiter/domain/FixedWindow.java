package org.poc.ratelimiter.limiter.domain;

import java.time.Duration;
import java.time.Instant;

/** Fixed window counting as a pure function: no clock, no storage. */
public final class FixedWindow {

    private FixedWindow() {
    }

    /**
     * The new counter and the answer for one request.
     *
     * @param state the counter to store in place of the old one
     */
    public record Step(WindowState state, Decision decision) {
    }

    /**
     * Counts one request at {@code now}.
     *
     * <p>A window starts at the first request and lasts the rule's window. An instant at or after the end
     * starts a new window at that request. A refused request leaves the state as it was, so it does not
     * extend the window. An instant before the end, such as a clock that went back a few milliseconds, stays
     * in the current window.
     *
     * @param previous the client's counter, or {@code null} when the client has none yet
     */
    public static Step step(final WindowState previous, final Rule rule, final Instant now) {
        final WindowState current = previous == null || !now.isBefore(previous.endsAt())
                ? new WindowState(0, now.plus(rule.window()))
                : previous;
        if (current.count() < rule.limit()) {
            final WindowState next = new WindowState(current.count() + 1, current.endsAt());
            final Decision allowed = new Decision(true, rule.limit() - next.count(),
                    timeLeft(now, next.endsAt()));
            return new Step(next, allowed);
        }
        return new Step(current, new Decision(false, 0, timeLeft(now, current.endsAt())));
    }

    private static Duration timeLeft(final Instant now, final Instant endsAt) {
        return Duration.between(now, endsAt);
    }
}
