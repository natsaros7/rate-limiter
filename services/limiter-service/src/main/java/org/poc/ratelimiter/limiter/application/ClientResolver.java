package org.poc.ratelimiter.limiter.application;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;

/**
 * Decides who a request is counted as. Only a known API key is an identity; anything else is the IP address.
 * A known key is {@code demo-} and five digits, numbered 1 to the demo key count. The first pro-key-count keys
 * are pro, the rest free. Nothing here does a DNS lookup, and a key never causes an exception.
 */
public final class ClientResolver {

    private static final Pattern DEMO_KEY = Pattern.compile("demo-([0-9]{5})");
    private static final int UNKNOWN = 0;

    private final int demoKeyCount;
    private final int proKeyCount;

    public ClientResolver(final int demoKeyCount, final int proKeyCount) {
        this.demoKeyCount = demoKeyCount;
        this.proKeyCount = proKeyCount;
    }

    /** The plan of a known key, or {@link Plan#FREE} for any other key. */
    public Plan planFor(final String apiKey) {
        final int number = keyNumber(apiKey);
        return number != UNKNOWN && number <= proKeyCount ? Plan.PRO : Plan.FREE;
    }

    /**
     * The counter identity for one request under {@code rule}: the key when the rule counts keys and the key is
     * known, else the address.
     *
     * @throws org.poc.ratelimiter.limiter.domain.InvalidClientAddressException when the address is not an IP literal
     */
    public ClientId clientFor(final Rule rule, final String apiKey, final String address) {
        if (rule.per() == Rule.Per.KEY_OR_IP && keyNumber(apiKey) != UNKNOWN) {
            return ClientId.ofKey(apiKey);
        }
        return ClientId.ofIp(address);
    }

    /** The number of a known demo key, or {@link #UNKNOWN}. */
    private int keyNumber(final String apiKey) {
        if (apiKey == null) {
            return UNKNOWN;
        }
        final Matcher matcher = DEMO_KEY.matcher(apiKey);
        if (!matcher.matches()) {
            return UNKNOWN;
        }
        final int number = Integer.parseInt(matcher.group(1));
        return number >= 1 && number <= demoKeyCount ? number : UNKNOWN;
    }
}
