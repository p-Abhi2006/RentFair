package com.rentfair.config;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

@Configuration
@ConfigurationProperties(prefix = "serpapi")
@Validated
public class SerpApiProperties {

    private String baseUrl = "https://serpapi.com/search";
    private String engine = "google";
    private String apiKey = "";

    @Min(value = 1, message = "timeoutSeconds must be greater than 0")
    private int timeoutSeconds = 15;

    // Outbound rate limiting (Layer 2: application-wide burst-and-average-rate limiter)
    private boolean outboundRateLimitEnabled = true;

    @Min(value = 1, message = "outboundRateLimitCapacity must be greater than 0")
    private long outboundRateLimitCapacity = 20;

    @Min(value = 1, message = "outboundRateLimitRefillTokens must be greater than 0")
    private long outboundRateLimitRefillTokens = 30;

    @Min(value = 1, message = "outboundRateLimitRefillDurationSeconds must be greater than 0")
    private long outboundRateLimitRefillDurationSeconds = 60;

    @PostConstruct
    public void validate() {
        if (timeoutSeconds <= 0) {
            throw new IllegalStateException("serpapi.timeout-seconds must be greater than 0. Found: " + timeoutSeconds);
        }
        if (outboundRateLimitEnabled) {
            if (outboundRateLimitCapacity <= 0) {
                throw new IllegalStateException("serpapi.outbound-rate-limit-capacity must be greater than 0. Found: " + outboundRateLimitCapacity);
            }
            if (outboundRateLimitRefillTokens <= 0) {
                throw new IllegalStateException("serpapi.outbound-rate-limit-refill-tokens must be greater than 0. Found: " + outboundRateLimitRefillTokens);
            }
            if (outboundRateLimitRefillDurationSeconds <= 0) {
                throw new IllegalStateException("serpapi.outbound-rate-limit-refill-duration-seconds must be greater than 0. Found: " + outboundRateLimitRefillDurationSeconds);
            }
        }
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getEngine() {
        return engine;
    }

    public void setEngine(String engine) {
        this.engine = engine;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public boolean isOutboundRateLimitEnabled() {
        return outboundRateLimitEnabled;
    }

    public void setOutboundRateLimitEnabled(boolean outboundRateLimitEnabled) {
        this.outboundRateLimitEnabled = outboundRateLimitEnabled;
    }

    public long getOutboundRateLimitCapacity() {
        return outboundRateLimitCapacity;
    }

    public void setOutboundRateLimitCapacity(long outboundRateLimitCapacity) {
        this.outboundRateLimitCapacity = outboundRateLimitCapacity;
    }

    public long getOutboundRateLimitRefillTokens() {
        return outboundRateLimitRefillTokens;
    }

    public void setOutboundRateLimitRefillTokens(long outboundRateLimitRefillTokens) {
        this.outboundRateLimitRefillTokens = outboundRateLimitRefillTokens;
    }

    public long getOutboundRateLimitRefillDurationSeconds() {
        return outboundRateLimitRefillDurationSeconds;
    }

    public void setOutboundRateLimitRefillDurationSeconds(long outboundRateLimitRefillDurationSeconds) {
        this.outboundRateLimitRefillDurationSeconds = outboundRateLimitRefillDurationSeconds;
    }
}
