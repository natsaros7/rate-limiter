package org.poc.ratelimiter.limiter.application.port.out;

import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.Rule;

/** Counts requests per rule and client. Implementations make read, decide and write one step per counter. */
public interface QuotaStore {

    /**
     * Counts one request for {@code client} under {@code rule} and answers whether it passes.
     *
     * @throws QuotaUnavailableException when the store cannot count, for example because it is full
     */
    Decision tryAcquire(Rule rule, ClientId client);
}
