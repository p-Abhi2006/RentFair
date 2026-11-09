package com.rentfair.ratelimit;

import com.rentfair.config.RateLimitProperties;
import com.rentfair.exception.RateLimitExceededException;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Service managing rate limit token consumption and weighted cost calculations.
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    private final RateLimitRegistry registry;
    private final RateLimitProperties properties;

    public RateLimitService(RateLimitRegistry registry, RateLimitProperties properties) {
        this.registry = registry;
        this.properties = properties;
    }

    /**
     * Consumes tokens for a multi-locality market comparison request.
     * Each valid distinct locality costs exactly 1 token.
     *
     * @param clientIp      Resolved client IP address
     * @param localityCount Number of distinct valid localities (e.g. 2 to 5)
     * @throws RateLimitExceededException if tokens cannot be consumed
     */
    public void consumeComparisonTokens(String clientIp, int localityCount) {
        if (!properties.isEnabled() || localityCount <= 0) {
            return;
        }

        Bucket bucket = registry.resolveBucket(RateLimitTier.COMPARISON, clientIp);
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(localityCount);

        if (!probe.isConsumed()) {
            long retryAfterSeconds = Math.max(1, (long) Math.ceil(probe.getNanosToWaitForRefill() / 1_000_000_000.0));
            log.warn("Rate limit exceeded for comparison: IP={}, requiredTokens={}, retryAfter={}s",
                    clientIp, localityCount, retryAfterSeconds);
            throw new RateLimitExceededException(
                    "Market comparison rate limit exceeded. Required " + localityCount +
                    " tokens. Please retry later.",
                    retryAfterSeconds,
                    RateLimitTier.COMPARISON.getTierName(),
                    localityCount
            );
        }
    }

    /**
     * Attempts to consume a specified number of tokens from the given tier.
     *
     * @param tier     Target rate limit tier
     * @param clientIp Resolved client IP address
     * @param tokens   Number of tokens to consume
     * @return ConsumptionProbe detailing success, remaining tokens, and refill wait time
     */
    public ConsumptionProbe tryConsume(RateLimitTier tier, String clientIp, long tokens) {
        if (!properties.isEnabled()) {
            return ConsumptionProbe.consumed(Long.MAX_VALUE, 0);
        }
        Bucket bucket = registry.resolveBucket(tier, clientIp);
        return bucket.tryConsumeAndReturnRemaining(tokens);
    }
}
