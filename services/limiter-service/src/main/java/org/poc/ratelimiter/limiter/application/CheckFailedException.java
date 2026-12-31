package org.poc.ratelimiter.limiter.application;

/**
 * A request could not be counted: the address is not an IP literal, or the store is full. It carries the rule id
 * when a rule had matched, else {@code null}, so the web adapter can label its metric. The cause says which one.
 */
public final class CheckFailedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String ruleId;

    public CheckFailedException(final String ruleId, final RuntimeException cause) {
        super(cause.getMessage(), cause);
        this.ruleId = ruleId;
    }

    /** The id of the rule that applied, or {@code null} when the failure came before any rule matched. */
    public String ruleId() {
        return ruleId;
    }
}
