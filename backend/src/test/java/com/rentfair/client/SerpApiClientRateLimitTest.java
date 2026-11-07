package com.rentfair.client;

import com.rentfair.config.SerpApiProperties;
import com.rentfair.exception.SerpApiRateLimitException;
import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.web.client.RestClient;

import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

class SerpApiClientRateLimitTest {

    private MockTimeMeter mockTimeMeter;
    private SerpApiProperties properties;
    private RestClient restClientMock;
    private SerpApiClient client;

    @BeforeEach
    void setUp() {
        mockTimeMeter = new MockTimeMeter();
        properties = new SerpApiProperties();
        properties.setApiKey("test-valid-serpapi-key");
        properties.setOutboundRateLimitEnabled(true);
        properties.setOutboundRateLimitCapacity(3);
        properties.setOutboundRateLimitRefillTokens(1);
        properties.setOutboundRateLimitRefillDurationSeconds(60);

        restClientMock = Mockito.mock(RestClient.class);
        client = new SerpApiClient(restClientMock, properties, mockTimeMeter);
    }

    @Test
    @DisplayName("Outbound limiter rejects excess requests and protects external SerpApi quota before network call")
    void outboundLimiterProtectsSerpApiQuota() {
        // Consume all 3 capacity tokens directly on the outbound bucket
        assertThat(client.getOutboundBucket().tryConsume(1)).isTrue();
        assertThat(client.getOutboundBucket().tryConsume(1)).isTrue();
        assertThat(client.getOutboundBucket().tryConsume(1)).isTrue();

        // 4th request must be rejected by SerpApiClient before restClient is touched
        assertThatThrownBy(() -> client.search("2 BHK Whitefield"))
                .isInstanceOf(SerpApiRateLimitException.class)
                .satisfies(e -> {
                    SerpApiRateLimitException rle = (SerpApiRateLimitException) e;
                    assertThat(rle.getMessage()).contains("outbound rate limit");
                    assertThat(rle.getRetryAfterSeconds()).isGreaterThan(0);
                });

        // Verify that restClient was NEVER invoked because rate limiter blocked it
        verifyNoInteractions(restClientMock);
    }

    @Test
    @DisplayName("Virtual time advance refills outbound token bucket and unblocks requests")
    void virtualTimeAdvanceRefillsOutboundBucket() {
        // Consume all tokens
        for (int i = 0; i < 3; i++) {
            client.getOutboundBucket().tryConsume(1);
        }
        assertThat(client.getOutboundBucket().tryConsume(1)).isFalse();

        // Advance mock time by 60 seconds (1 token refilled)
        mockTimeMeter.addSeconds(60);

        assertThat(client.getOutboundBucket().tryConsume(1)).isTrue();
        assertThat(client.getOutboundBucket().tryConsume(1)).isFalse();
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
