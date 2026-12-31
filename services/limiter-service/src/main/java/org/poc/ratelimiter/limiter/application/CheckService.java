package org.poc.ratelimiter.limiter.application;

import java.util.Optional;
import org.poc.ratelimiter.limiter.application.port.in.CheckQuota;
import org.poc.ratelimiter.limiter.application.port.out.QuotaStore;
import org.poc.ratelimiter.limiter.application.port.out.QuotaUnavailableException;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.InvalidClientAddressException;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.poc.ratelimiter.limiter.domain.RuleBook;

/**
 * The address is checked first, so a bad one is refused on every path (design: a missing or invalid
 * X-Client-IP is 400). Then rule, then client, then store.
 */
public final class CheckService implements CheckQuota {

    private final RuleBook rules;
    private final ClientResolver clients;
    private final QuotaStore store;

    public CheckService(final RuleBook rules, final ClientResolver clients, final QuotaStore store) {
        this.rules = rules;
        this.clients = clients;
        this.store = store;
    }

    @Override
    public Optional<Verdict> check(final String path, final String apiKey, final String clientAddress) {
        try {
            ClientId.ofIp(clientAddress);
        } catch (final InvalidClientAddressException e) {
            throw new CheckFailedException(null, e);
        }
        final Plan plan = clients.planFor(apiKey);
        final Optional<Rule> rule = rules.find(path, plan);
        if (rule.isEmpty()) {
            return Optional.empty();
        }
        try {
            final ClientId client = clients.clientFor(rule.get(), apiKey, clientAddress);
            return Optional.of(new Verdict(rule.get(), store.tryAcquire(rule.get(), client)));
        } catch (InvalidClientAddressException | QuotaUnavailableException e) {
            throw new CheckFailedException(rule.get().id(), e);
        }
    }
}
