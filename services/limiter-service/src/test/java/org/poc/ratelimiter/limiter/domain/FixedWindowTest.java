package org.poc.ratelimiter.limiter.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class FixedWindowTest {

    private static final Instant START = Instant.parse("2026-12-30T10:00:00Z");

    private static Rule rule(final int limit, final Duration window) {
        return new Rule("test", "/test", null, limit, window, Rule.Per.IP);
    }

    @Test
    void should_refuse_when_limitReached() {
        final Rule rule = rule(1, Duration.ofSeconds(60));

        final FixedWindow.Step first = FixedWindow.step(null, rule, START);
        final FixedWindow.Step second = FixedWindow.step(first.state(), rule, START.plusMillis(1));

        assertThat(first.decision().allowed()).isTrue();
        assertThat(second.decision().allowed()).isFalse();
    }

    @Test
    void should_startNewWindow_when_windowEnded() {
        final Rule rule = rule(1, Duration.ofSeconds(10));
        final FixedWindow.Step first = FixedWindow.step(null, rule, START);
        final Instant endsAt = START.plusSeconds(10);

        final FixedWindow.Step justBefore = FixedWindow.step(first.state(), rule, endsAt.minusMillis(1));
        final FixedWindow.Step atEnd = FixedWindow.step(first.state(), rule, endsAt);

        // The end instant is outside the window: it starts a new one at that request.
        assertThat(justBefore.decision().allowed()).isFalse();
        assertThat(atEnd.decision().allowed()).isTrue();
        assertThat(atEnd.state()).isEqualTo(new WindowState(1, endsAt.plusSeconds(10)));
    }

    @Test
    void should_keepWindowEnd_when_refused() {
        final Rule rule = rule(1, Duration.ofSeconds(60));
        final FixedWindow.Step first = FixedWindow.step(null, rule, START);

        final FixedWindow.Step refused = FixedWindow.step(first.state(), rule, START.plusSeconds(5));

        assertThat(refused.decision().allowed()).isFalse();
        assertThat(refused.state().endsAt()).isEqualTo(first.state().endsAt());
        assertThat(refused.state().count()).isEqualTo(first.state().count());
    }

    @Test
    void should_keepCountAndWindowEnd_when_clockStepsBackInsideWindow() {
        final Rule rule = rule(3, Duration.ofSeconds(10));
        final FixedWindow.Step first = FixedWindow.step(null, rule, START);
        final FixedWindow.Step second = FixedWindow.step(first.state(), rule, START.plusSeconds(5));

        final FixedWindow.Step backwards = FixedWindow.step(second.state(), rule, START.plusSeconds(5).minusMillis(3));
        final FixedWindow.Step refused = FixedWindow.step(backwards.state(), rule, START.plusSeconds(5));

        assertThat(backwards.state()).isEqualTo(new WindowState(3, START.plusSeconds(10)));
        assertThat(backwards.decision().allowed()).isTrue();
        assertThat(refused.decision().allowed()).isFalse();
        assertThat(refused.state().endsAt()).isEqualTo(START.plusSeconds(10));
    }

    @Test
    void should_reportLeftAndTimeLeft_when_allowed() {
        final Rule rule = rule(3, Duration.ofSeconds(60));

        final Decision decision = FixedWindow.step(null, rule, START).decision();

        assertThat(decision.allowed()).isTrue();
        assertThat(decision.available()).isEqualTo(2);
        assertThat(decision.resetAfter()).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void should_reportZeroAvailableAndTimeLeft_when_refused() {
        final Rule rule = rule(1, Duration.ofSeconds(60));
        final FixedWindow.Step first = FixedWindow.step(null, rule, START);

        final Decision decision = FixedWindow.step(first.state(), rule, START.plusSeconds(15)).decision();

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.available()).isZero();
        assertThat(decision.resetAfter()).isEqualTo(Duration.ofSeconds(45));
    }

    @Test
    void should_reportFullWindowAndAvailableLimit_when_newWindowStarts() {
        final Rule rule = rule(2, Duration.ofSeconds(10));
        final FixedWindow.Step first = FixedWindow.step(null, rule, START);
        final FixedWindow.Step second = FixedWindow.step(first.state(), rule, START.plusSeconds(10));

        final Decision decision = second.decision();

        assertThat(decision.allowed()).isTrue();
        assertThat(decision.available()).isEqualTo(1);
        assertThat(decision.resetAfter()).isEqualTo(Duration.ofSeconds(10));
    }
}
