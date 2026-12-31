package org.poc.ratelimiter.limiter.application.port.in;

import java.util.Optional;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.Rule;

/** Answers whether one request may pass. The web adapter calls this; it is the use case behind the check. */
public interface CheckQuota {

    /**
     * Counts one request.
     *
     * @param path the normalised request path, from the edge
     * @param apiKey the API key header, or {@code null} when the request has none
     * @param clientAddress the client's IP address literal, from the edge
     * @return the rule that applied and what it decided, or empty when no rule covers the path (nothing is counted)
     */
    Optional<Verdict> check(String path, String apiKey, String clientAddress);

    /** The rule that applied to a request and the decision under it. */
    record Verdict(Rule rule, Decision decision) {
    }
}
