package com.rentfair.client;

import com.rentfair.client.dto.SerpApiResponse;
import com.rentfair.config.SerpApiProperties;
import com.rentfair.exception.MissingApiKeyException;
import com.rentfair.exception.SerpApiNetworkException;
import com.rentfair.exception.SerpApiRateLimitException;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.Refill;
import io.github.bucket4j.TimeMeter;
import io.github.bucket4j.local.LocalBucketBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;

/**
 * Client for interacting with the SerpApi Google search engine.
 * Includes Layer 2 outbound burst-and-average-rate limiting to govern external calls.
 */
@Component
public class SerpApiClient {

    private static final Logger log = LoggerFactory.getLogger(SerpApiClient.class);

    private final RestClient restClient;
    private final SerpApiProperties properties;
    private final Bucket outboundBucket;

    @org.springframework.beans.factory.annotation.Autowired
    public SerpApiClient(RestClient restClient, SerpApiProperties properties) {
        this(restClient, properties, null);
    }

    public SerpApiClient(RestClient restClient, SerpApiProperties properties, TimeMeter timeMeter) {
        this.restClient = restClient;
        this.properties = properties;

        Bandwidth limit = Bandwidth.classic(
                properties.getOutboundRateLimitCapacity(),
                Refill.greedy(
                        properties.getOutboundRateLimitRefillTokens(),
                        Duration.ofSeconds(properties.getOutboundRateLimitRefillDurationSeconds())
                )
        );

        LocalBucketBuilder builder = Bucket.builder().addLimit(limit);
        if (timeMeter != null) {
            builder.withCustomTimePrecision(timeMeter);
        }
        this.outboundBucket = builder.build();
    }

    /**
     * Returns the internal outbound Bucket for testing or metrics inspection.
     */
    public Bucket getOutboundBucket() {
        return outboundBucket;
    }

    /**
     * Executes a Google search query against SerpApi and returns the raw SerpApiResponse.
     */
    public SerpApiResponse search(String query) {
        String apiKey = properties.getApiKey();
        if (apiKey == null || apiKey.trim().isEmpty() || "your_serpapi_api_key_here".equals(apiKey)) {
            throw new MissingApiKeyException("SERPAPI_API_KEY is missing or unconfigured. Please set it in .env or your environment.");
        }

        // Layer 2 Outbound Rate Limiting Check
        if (properties.isOutboundRateLimitEnabled()) {
            ConsumptionProbe probe = outboundBucket.tryConsumeAndReturnRemaining(1);
            if (!probe.isConsumed()) {
                long retryAfter = Math.max(1, (long) Math.ceil(probe.getNanosToWaitForRefill() / 1_000_000_000.0));
                log.warn("Application-wide SerpApi outbound rate limit reached. Retry after {} seconds.", retryAfter);
                throw new SerpApiRateLimitException(
                        "SerpApi outbound rate limit exceeded. Please retry later.",
                        retryAfter
                );
            }
        }

        URI uri = UriComponentsBuilder.fromHttpUrl(properties.getBaseUrl())
                .queryParam("engine", properties.getEngine())
                .queryParam("q", query)
                .queryParam("api_key", apiKey)
                .queryParam("gl", "in")
                .queryParam("hl", "en")
                .queryParam("num", "20")
                .build()
                .toUri();

        log.info("Dispatching search query to SerpApi (engine={}, query='{}')", properties.getEngine(), query);

        try {
            SerpApiResponse response = restClient.get()
                    .uri(uri)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                        int statusCode = res.getStatusCode().value();
                        if (statusCode == 429) {
                            throw new SerpApiRateLimitException("SerpApi query rate limit reached (HTTP 429).", 60);
                        }
                        if (statusCode == 401 || statusCode == 403) {
                            throw new MissingApiKeyException("Invalid or unauthorized SERPAPI_API_KEY.");
                        }
                        throw new SerpApiNetworkException("SerpApi client error: HTTP " + statusCode);
                    })
                    .onStatus(HttpStatusCode::is5xxServerError, (req, res) -> {
                        throw new SerpApiNetworkException("SerpApi upstream service error: HTTP " + res.getStatusCode().value());
                    })
                    .body(SerpApiResponse.class);

            if (response == null) {
                throw new SerpApiNetworkException("Received null response payload from SerpApi.");
            }

            if (response.getError() != null && !response.getError().trim().isEmpty()) {
                String errorMsg = sanitizeMessage(response.getError(), apiKey);
                log.warn("SerpApi returned error message: {}", errorMsg);
                if (errorMsg.toLowerCase().contains("api_key") || errorMsg.toLowerCase().contains("invalid key")) {
                    throw new MissingApiKeyException("SerpApi rejected API key: " + errorMsg);
                }
                if (errorMsg.toLowerCase().contains("rate") || errorMsg.toLowerCase().contains("quota")) {
                    throw new SerpApiRateLimitException("SerpApi rate limit/quota reached: " + errorMsg, 60);
                }
                throw new SerpApiNetworkException("SerpApi error: " + errorMsg);
            }

            return response;

        } catch (MissingApiKeyException | SerpApiRateLimitException | SerpApiNetworkException e) {
            throw e;
        } catch (Exception e) {
            String safeMessage = sanitizeMessage(e.getMessage(), apiKey);
            boolean isTimeout = isTimeoutException(e);
            if (isTimeout) {
                log.error("Timeout connecting to SerpApi: {}", safeMessage);
                throw new SerpApiNetworkException("Connection or read timed out while connecting to SerpApi: " + safeMessage, new RuntimeException(safeMessage));
            } else {
                log.error("Failed to connect to SerpApi: {}", safeMessage);
                throw new SerpApiNetworkException("Network error while connecting to SerpApi: " + safeMessage, new RuntimeException(safeMessage));
            }
        }
    }

    public String sanitizeMessage(String message, String apiKey) {
        if (message == null || message.trim().isEmpty()) {
            return "Connection error";
        }
        String sanitized = message;
        if (apiKey != null && !apiKey.trim().isEmpty()) {
            sanitized = sanitized.replace(apiKey, "***");
        }
        sanitized = sanitized.replaceAll("(?i)(api_key=)[^&\\s\"'>]+", "$1***");
        return sanitized;
    }

    public boolean isTimeoutException(Throwable t) {
        Throwable current = t;
        while (current != null) {
            if (current instanceof java.net.SocketTimeoutException
                    || current instanceof java.util.concurrent.TimeoutException
                    || current.getClass().getName().contains("Timeout")) {
                return true;
            }
            String msg = current.getMessage();
            if (msg != null && (msg.toLowerCase().contains("timed out") || msg.toLowerCase().contains("timeout"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
