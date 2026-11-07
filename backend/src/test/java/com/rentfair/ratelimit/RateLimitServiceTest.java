package com.rentfair.ratelimit;

import com.rentfair.config.RateLimitProperties;
import com.rentfair.exception.RateLimitExceededException;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimitServiceTest {

    private MockTimeMeter mockTimeMeter;
    private RateLimitProperties properties;
    private RateLimitRegistry registry;
    private RateLimitService service;

    @BeforeEach
    void setUp() {
        mockTimeMeter = new MockTimeMeter();
        properties = new RateLimitProperties();
        properties.setEnabled(true);

        // Configure test tier capacities:
        // Comparison: capacity=10, refill=4 tokens per 60s
        properties.getTiers().setComparison(new RateLimitProperties.TierConfig(10, 4, 60));
        // Search: capacity=5, refill=2 tokens per 60s
        properties.getTiers().setSearch(new RateLimitProperties.TierConfig(5, 2, 60));
        // Database: capacity=10, refill=5 tokens per 60s
        properties.getTiers().setDatabase(new RateLimitProperties.TierConfig(10, 5, 60));

        registry = new RateLimitRegistry(properties, mockTimeMeter);
        service = new RateLimitService(registry, properties);
    }

    @Test
    @DisplayName("Single token consumption succeeds up to capacity and fails when exhausted")
    void capacityAndExhaustion() {
        String clientIp = "192.168.1.10";

        for (int i = 0; i < 5; i++) {
            ConsumptionProbe probe = service.tryConsume(RateLimitTier.SEARCH, clientIp, 1);
            assertThat(probe.isConsumed()).isTrue();
        }

        // 6th request exceeds search tier capacity (5)
        ConsumptionProbe exhaustedProbe = service.tryConsume(RateLimitTier.SEARCH, clientIp, 1);
        assertThat(exhaustedProbe.isConsumed()).isFalse();
        assertThat(exhaustedProbe.getNanosToWaitForRefill()).isGreaterThan(0);
    }

    @Test
    @DisplayName("Tokens refill deterministically when virtual time advances without Thread.sleep")
    void virtualTimeRefill() {
        String clientIp = "192.168.1.20";

        // Exhaust search capacity (5 tokens)
        for (int i = 0; i < 5; i++) {
            service.tryConsume(RateLimitTier.SEARCH, clientIp, 1);
        }
        assertThat(service.tryConsume(RateLimitTier.SEARCH, clientIp, 1).isConsumed()).isFalse();

        // Advance mock time by 30 seconds (half of 60s refill window -> 1 token refilled)
        mockTimeMeter.addSeconds(30);

        ConsumptionProbe refilledProbe = service.tryConsume(RateLimitTier.SEARCH, clientIp, 1);
        assertThat(refilledProbe.isConsumed()).isTrue();

        // Immediately subsequent token is rejected since only 1 refilled
        assertThat(service.tryConsume(RateLimitTier.SEARCH, clientIp, 1).isConsumed()).isFalse();
    }

    @Test
    @DisplayName("Independent IP addresses do not interfere with each other's buckets")
    void perClientIpIsolation() {
        String clientA = "10.0.0.1";
        String clientB = "10.0.0.2";

        // Exhaust client A
        for (int i = 0; i < 5; i++) {
            service.tryConsume(RateLimitTier.SEARCH, clientA, 1);
        }
        assertThat(service.tryConsume(RateLimitTier.SEARCH, clientA, 1).isConsumed()).isFalse();

        // Client B must still have full 5 tokens available
        ConsumptionProbe clientBProbe = service.tryConsume(RateLimitTier.SEARCH, clientB, 1);
        assertThat(clientBProbe.isConsumed()).isTrue();
        assertThat(clientBProbe.getRemainingTokens()).isEqualTo(4);
    }

    @Test
    @DisplayName("Multi-locality comparison consumes tokens proportional to locality count")
    void weightedLocalityConsumption() {
        String client = "192.168.1.50";

        // Comparison tier capacity = 10
        // Consume 3 localities -> costs 3 tokens (leaves 7)
        service.consumeComparisonTokens(client, 3);

        // Consume 5 localities -> costs 5 tokens (leaves 2)
        service.consumeComparisonTokens(client, 5);

        // Next 5-locality request requires 5 tokens, but only 2 remain -> throws RateLimitExceededException
        assertThatThrownBy(() -> service.consumeComparisonTokens(client, 5))
                .isInstanceOf(RateLimitExceededException.class)
                .satisfies(e -> {
                    RateLimitExceededException rle = (RateLimitExceededException) e;
                    assertThat(rle.getRequestedTokens()).isEqualTo(5);
                    assertThat(rle.getRetryAfterSeconds()).isGreaterThan(0);
                    assertThat(rle.getTier()).isEqualTo("comparison");
                });
    }

    @Test
    @DisplayName("Retry-After reflects the full time required to replenish all missing tokens")
    void retryAfterReflectsFullMissingTokenCost() {
        String client = "192.168.1.60";

        // Consume all 10 tokens from comparison tier
        service.consumeComparisonTokens(client, 5);
        service.consumeComparisonTokens(client, 5);

        // Request 4 tokens when 0 are available.
        // Refill rate is 4 tokens per 60 seconds (15s per token).
        // 4 tokens will take ~60 seconds.
        assertThatThrownBy(() -> service.consumeComparisonTokens(client, 4))
                .isInstanceOf(RateLimitExceededException.class)
                .satisfies(e -> {
                    RateLimitExceededException rle = (RateLimitExceededException) e;
                    // Should be approximately 60 seconds
                    assertThat(rle.getRetryAfterSeconds()).isBetween(59L, 60L);
                });
    }

    @Test
    @DisplayName("Concurrent token consumption maintains consistency without race conditions")
    void concurrentConsumption() throws InterruptedException {
        String client = "192.168.1.70";
        int totalRequests = 20;
        int capacity = 10;
        properties.getTiers().setComparison(new RateLimitProperties.TierConfig(capacity, 1, 3600));

        RateLimitRegistry freshRegistry = new RateLimitRegistry(properties, mockTimeMeter);
        RateLimitService freshService = new RateLimitService(freshRegistry, properties);

        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalRequests);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        for (int i = 0; i < totalRequests; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    ConsumptionProbe probe = freshService.tryConsume(RateLimitTier.COMPARISON, client, 1);
                    if (probe.isConsumed()) {
                        successCount.incrementAndGet();
                    } else {
                        rejectedCount.incrementAndGet();
                    }
                } catch (Exception ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertThat(successCount.get()).isEqualTo(capacity);
        assertThat(rejectedCount.get()).isEqualTo(totalRequests - capacity);
    }

    @Test
    @DisplayName("Caffeine cache bounds maximum client buckets")
    void cacheBoundsMaximumEntries() {
        RateLimitProperties smallProps = new RateLimitProperties();
        smallProps.setCacheMaxSize(5); // Bound to 5
        smallProps.setCacheExpireMinutes(10);
        RateLimitRegistry smallRegistry = new RateLimitRegistry(smallProps, mockTimeMeter);

        for (int i = 0; i < 20; i++) {
            smallRegistry.resolveBucket(RateLimitTier.SEARCH, "10.0.0." + i);
        }

        // Trigger Caffeine maintenance to evict over-capacity entries
        smallRegistry.getCache(RateLimitTier.SEARCH).cleanUp();

        assertThat(smallRegistry.getCache(RateLimitTier.SEARCH).estimatedSize())
                .isLessThanOrEqualTo(5);
    }

    static class MockTimeMeter implements TimeMeter {
        private final AtomicLong currentTimeNanos = new AtomicLong(1_000_000_000_000L);

        @Override
        public long currentTimeNanos() {
            return currentTimeNanos.get();
        }

        @Override
        public boolean isWallClockBased() {
            return false;
        }

        public void addSeconds(long seconds) {
            currentTimeNanos.addAndGet(seconds * 1_000_000_000L);
        }
    }
}
