package org.poc.ratelimiter.limiter.application.port.out;

/** The quota store cannot count this request. The web adapter maps this to 500, so the edge applies the route's setting. */
public final class QuotaUnavailableException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public QuotaUnavailableException(final String message) {
        super(message);
    }
}
