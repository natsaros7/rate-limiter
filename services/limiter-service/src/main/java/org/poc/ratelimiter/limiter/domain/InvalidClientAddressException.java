package org.poc.ratelimiter.limiter.domain;

/** The client address is not an IP address literal. The web adapter maps this to 400. */
public final class InvalidClientAddressException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    public InvalidClientAddressException(final String message) {
        super(message);
    }
}
