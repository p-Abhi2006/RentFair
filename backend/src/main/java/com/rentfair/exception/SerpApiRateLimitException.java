package com.rentfair.exception;

public class SerpApiRateLimitException extends RuntimeException {

    private final long retryAfterSeconds;

    public SerpApiRateLimitException(String message) {
        this(message, 60);
    }

    public SerpApiRateLimitException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
