package org.poc.ratelimiter.limiter.adapter.out.memory;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** The sweep runs from the scheduler alone: this test never calls {@code sweep()}. */
@SpringBootTest(properties = "limiter.sweep-interval=50ms")
class CounterSweepIT {

    private static final long DEADLINE_MILLIS = 10_000;

    @Autowired
    private InMemoryQuotaStore store;

    @Test
    void should_dropEndedWindow_when_onlyTheScheduleRuns() throws InterruptedException {
        final Rule rule = new Rule("sweep-test", "/sweep", Plan.FREE, 1, Duration.ofSeconds(1), Rule.Per.IP);
        store.tryAcquire(rule, ClientId.ofIp("203.0.113.9"));
        assertThat(store.size()).isEqualTo(1);

        final long deadline = System.currentTimeMillis() + DEADLINE_MILLIS;
        while (store.size() != 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }

        assertThat(store.size()).isZero();
    }
}
