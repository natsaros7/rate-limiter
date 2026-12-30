package org.poc.ratelimiter.limiter.adapter.out.memory;

import java.time.Instant;
import java.time.InstantSource;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.poc.ratelimiter.limiter.application.port.out.QuotaStore;
import org.poc.ratelimiter.limiter.application.port.out.QuotaUnavailableException;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.FixedWindow;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.poc.ratelimiter.limiter.domain.WindowState;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Counters in this process's memory. Each counter is changed only inside {@link ConcurrentHashMap#compute}, so
 * read, decide and write happen as one step per key. A counter of an ended window is removed by {@link #sweep()}.
 *
 * <p>At most {@code maxCounters} counters are kept. The size is reserved before a new counter is inserted, so
 * concurrent new clients cannot overshoot the cap. Existing counters are never evicted to make room.
 */
public final class InMemoryQuotaStore implements QuotaStore {

    static final int DEFAULT_MAX_COUNTERS = 100_000;

    private final InstantSource clock;
    private final int maxCounters;
    private final ConcurrentHashMap<Key, WindowState> counters = new ConcurrentHashMap<>();
    private final AtomicInteger size = new AtomicInteger();

    public InMemoryQuotaStore(final InstantSource clock) {
        this(clock, DEFAULT_MAX_COUNTERS);
    }

    public InMemoryQuotaStore(final InstantSource clock, final int maxCounters) {
        this.clock = clock;
        this.maxCounters = maxCounters;
    }

    /** One counter: a rule and a client. */
    private record Key(String ruleId, ClientId client) {
    }

    @Override
    public Decision tryAcquire(final Rule rule, final ClientId client) {
        final Key key = new Key(rule.id(), client);
        Optional<Decision> answer = attempt(key, rule);
        if (answer.isEmpty()) {
            sweep();
            answer = attempt(key, rule);
        }
        return answer.orElseThrow(() -> new QuotaUnavailableException("quota store is full"));
    }

    /** Empty when the client is new and the store has no room for it. */
    private Optional<Decision> attempt(final Key key, final Rule rule) {
        final Decision[] answer = new Decision[1];
        counters.compute(key, (k, previous) -> {
            if (previous == null && !reserveSlot()) {
                return null;
            }
            final FixedWindow.Step step = FixedWindow.step(previous, rule, clock.instant());
            answer[0] = step.decision();
            return step.state();
        });
        return Optional.ofNullable(answer[0]);
    }

    /** Takes one slot for a new counter; false when the store is at its cap. */
    private boolean reserveSlot() {
        int current;
        do {
            current = size.get();
            if (current >= maxCounters) {
                return false;
            }
        } while (!size.compareAndSet(current, current + 1));
        return true;
    }

    /** Removes the counters whose window has ended by the clock. Live counters stay. */
    @Scheduled(fixedDelayString = "${limiter.sweep-interval:10s}")
    public void sweep() {
        final Instant now = clock.instant();
        for (final Key key : counters.keySet()) {
            counters.computeIfPresent(key, (k, state) -> {
                if (now.isBefore(state.endsAt())) {
                    return state;
                }
                size.decrementAndGet();
                return null;
            });
        }
    }

    int size() {
        return counters.size();
    }
}
