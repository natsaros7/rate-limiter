package org.poc.ratelimiter.limiter.adapter.out.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.poc.ratelimiter.limiter.application.port.out.QuotaUnavailableException;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;

class InMemoryQuotaStoreTest {

    private static final Instant START = Instant.parse("2026-12-30T10:00:00Z");
    private static final ClientId FIRST = ClientId.ofIp("203.0.113.1");
    private static final ClientId SECOND = ClientId.ofIp("203.0.113.2");
    private static final ClientId THIRD = ClientId.ofIp("203.0.113.3");

    private static Rule rule(final int limit, final Duration window) {
        return new Rule("test", "/test", Plan.FREE, limit, window, Rule.Per.IP);
    }

    /** A clock the test moves by hand. */
    private static final class ManualClock implements InstantSource {

        private Instant now;

        ManualClock(final Instant start) {
            this.now = start;
        }

        @Override
        public Instant instant() {
            return now;
        }

        void advance(final Duration by) {
            now = now.plus(by);
        }
    }

    @Test
    void should_allowExactlyLimit_when_calledFromManyThreads() throws Exception {
        final int threads = 32;
        final int calls = 10_000;
        final int limit = 100;
        final InMemoryQuotaStore store = new InMemoryQuotaStore(InstantSource.fixed(START), 100_000);
        final Rule rule = rule(limit, Duration.ofSeconds(60));
        final CountDownLatch start = new CountDownLatch(1);
        final ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            final List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < calls; i++) {
                final Callable<Boolean> call = () -> {
                    start.await();
                    return store.tryAcquire(rule, FIRST).allowed();
                };
                results.add(pool.submit(call));
            }
            start.countDown();
            int allowed = 0;
            for (final Future<Boolean> result : results) {
                if (result.get()) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(limit);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void should_dropEndedWindows_when_swept() {
        final ManualClock clock = new ManualClock(START);
        final InMemoryQuotaStore store = new InMemoryQuotaStore(clock, 100_000);
        final Rule rule = rule(1, Duration.ofSeconds(10));
        store.tryAcquire(rule, FIRST);
        clock.advance(Duration.ofSeconds(5));
        store.tryAcquire(rule, SECOND);
        clock.advance(Duration.ofSeconds(5));

        store.sweep();

        assertThat(store.size()).isEqualTo(1);
        assertThat(store.tryAcquire(rule, SECOND).allowed()).isFalse();
    }

    @Test
    void should_fail_when_full() {
        final InMemoryQuotaStore store = new InMemoryQuotaStore(InstantSource.fixed(START), 2);
        final Rule rule = rule(1, Duration.ofSeconds(60));
        store.tryAcquire(rule, FIRST);
        store.tryAcquire(rule, SECOND);

        assertThatThrownBy(() -> store.tryAcquire(rule, THIRD))
                .isInstanceOf(QuotaUnavailableException.class);
    }

    @Test
    void should_keepDeciding_when_fullForExistingClient() {
        final InMemoryQuotaStore store = new InMemoryQuotaStore(InstantSource.fixed(START), 2);
        final Rule rule = rule(1, Duration.ofSeconds(60));
        store.tryAcquire(rule, FIRST);
        store.tryAcquire(rule, SECOND);

        final Decision decision = store.tryAcquire(rule, FIRST);

        assertThat(decision.allowed()).isFalse();
    }

    @Test
    void should_admitNewClient_when_sweepFreedRoom() {
        final ManualClock clock = new ManualClock(START);
        final InMemoryQuotaStore store = new InMemoryQuotaStore(clock, 2);
        final Rule rule = rule(1, Duration.ofSeconds(10));
        store.tryAcquire(rule, FIRST);
        clock.advance(Duration.ofSeconds(5));
        store.tryAcquire(rule, SECOND);
        clock.advance(Duration.ofSeconds(5));

        final Decision decision = store.tryAcquire(rule, THIRD);

        assertThat(decision.allowed()).isTrue();
        assertThat(store.size()).isEqualTo(2);
    }
}
