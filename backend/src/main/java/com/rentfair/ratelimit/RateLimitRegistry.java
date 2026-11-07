package com.rentfair.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.rentfair.config.RateLimitProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import io.github.bucket4j.TimeMeter;
import io.github.bucket4j.local.LocalBucketBuilder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * Bounded Caffeine cache registry for per-client Bucket4j rate limiters.
 * <p>
 * Bounded with maximumSize and expireAfterAccess to prevent heap exhaustion.
 * Because eviction duration (e.g. 10 minutes) exceeds full-bucket refill duration (<= 2.5 minutes),
 * evicting idle buckets confers zero unauthorized tokens.
 */
@Component
public class RateLimitRegistry {

    private final RateLimitProperties properties;
    private final TimeMeter timeMeter;
    private final Map<RateLimitTier, Cache<String, Bucket>> caches = new EnumMap<>(RateLimitTier.class);

    @org.springframework.beans.factory.annotation.Autowired
    public RateLimitRegistry(RateLimitProperties properties) {
        this(properties, null);
    }

    public RateLimitRegistry(RateLimitProperties properties, TimeMeter timeMeter) {
        this.properties = properties;
        this.timeMeter = timeMeter;
        for (RateLimitTier tier : RateLimitTier.values()) {
            this.caches.put(tier, Caffeine.newBuilder()
                    .maximumSize(properties.getCacheMaxSize())
                    .expireAfterAccess(Duration.ofMinutes(properties.getCacheExpireMinutes()))
                    .build());
        }
    }

    /**
     * Resolves or creates a token bucket for the specified tier and client identifier.
     */
    public Bucket resolveBucket(RateLimitTier tier, String clientIp) {
        String key = (clientIp != null && !clientIp.isBlank()) ? clientIp.trim() : "anonymous";
        return caches.get(tier).get(key, k -> createBucketForTier(tier));
    }

    /**
     * Returns the underlying Caffeine cache for inspection or testing.
     */
    public Cache<String, Bucket> getCache(RateLimitTier tier) {
        return caches.get(tier);
    }

    private Bucket createBucketForTier(RateLimitTier tier) {
        RateLimitProperties.TierConfig tierConfig = properties.getTierConfig(tier);
        Bandwidth bandwidth = Bandwidth.classic(
                tierConfig.getCapacity(),
                Refill.greedy(
                        tierConfig.getRefillTokens(),
                        Duration.ofSeconds(tierConfig.getRefillDurationSeconds())
                )
        );

        LocalBucketBuilder builder = Bucket.builder().addLimit(bandwidth);
        if (timeMeter != null) {
            builder.withCustomTimePrecision(timeMeter);
        }
        return builder.build();
    }
}
