package com.rentfair.exception;

/**
 * Thrown when an ingress API rate limit or locality cost limit has been exceeded.
 */
public class RateLimitExceededException extends RuntimeException {

    private final long retryAfterSeconds;
    private final String tier;
    private final long requestedTokens;

    public RateLimitExceededException(String message, long retryAfterSeconds, String tier, long requestedTokens) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
        this.tier = tier;
        this.requestedTokens = requestedTokens;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public String getTier() {
        return tier;
    }

    public long getRequestedTokens() {
        return requestedTokens;
    }
}
