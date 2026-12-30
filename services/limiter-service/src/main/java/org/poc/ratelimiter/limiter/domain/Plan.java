package org.poc.ratelimiter.limiter.domain;

/** The plans a known API key can have. A client without a known key is on {@link #FREE}. */
public enum Plan {
    FREE,
    PRO
}
