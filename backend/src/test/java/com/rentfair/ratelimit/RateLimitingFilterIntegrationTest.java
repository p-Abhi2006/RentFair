package com.rentfair.ratelimit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.client.SerpApiClient;
import com.rentfair.client.dto.SerpApiResponse;
import com.rentfair.dto.LocationComparisonRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "rentfair.rate-limit.enabled=true",
        "rentfair.rate-limit.trusted-proxies=",
        "rentfair.rate-limit.tiers.comparison.capacity=4",
        "rentfair.rate-limit.tiers.comparison.refill-tokens=1",
        "rentfair.rate-limit.tiers.comparison.refill-duration-seconds=60",
        "rentfair.rate-limit.tiers.search.capacity=3",
        "rentfair.rate-limit.tiers.search.refill-tokens=1",
        "rentfair.rate-limit.tiers.search.refill-duration-seconds=60",
        "rentfair.rate-limit.tiers.database.capacity=3",
        "rentfair.rate-limit.tiers.database.refill-tokens=1",
        "rentfair.rate-limit.tiers.database.refill-duration-seconds=60",
        "rentfair.rate-limit.tiers.health.capacity=3",
        "rentfair.rate-limit.tiers.health.refill-tokens=1",
        "rentfair.rate-limit.tiers.health.refill-duration-seconds=60",
        "rentfair.rate-limit.tiers.finance.capacity=3",
        "rentfair.rate-limit.tiers.finance.refill-tokens=1",
        "rentfair.rate-limit.tiers.finance.refill-duration-seconds=60"
})
class RateLimitingFilterIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SerpApiClient serpApiClient;

    @Test
    @DisplayName("Tier 2 Search: Returns HTTP 429 and Retry-After header once capacity is exhausted")
    void searchEndpointRateLimiting() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());
        String clientIp = "192.168.100.10";

        // Capacity is 3: first 3 requests succeed
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/rentals/search")
                            .param("location", "Whitefield")
                            .with(request -> {
                                request.setRemoteAddr(clientIp);
                                return request;
                            }))
                    .andExpect(status().isOk());
        }

        // 4th request must be rejected with 429
        mockMvc.perform(get("/api/rentals/search")
                        .param("location", "Whitefield")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")))
                .andExpect(jsonPath("$.path", is("/api/rentals/search")))
                .andExpect(jsonPath("$.details", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    @DisplayName("Tier 3 Database: Throttles detail lookups once capacity is exhausted")
    void databaseEndpointRateLimiting() throws Exception {
        String clientIp = "192.168.100.20";

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/v1/rentals/non-existent-id")
                            .with(request -> {
                                request.setRemoteAddr(clientIp);
                                return request;
                            }))
                    .andExpect(status().isNotFound());
        }

        // 4th request exceeds database tier capacity (3)
        mockMvc.perform(get("/api/v1/rentals/non-existent-id")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));
    }

    @Test
    @DisplayName("Tier 4 Health: Isolated probe tier throttles without blindly exempting loopback")
    void healthProbeThrottlesWithoutLoopbackExemption() throws Exception {
        String loopbackIp = "127.0.0.1";

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/health")
                            .with(request -> {
                                request.setRemoteAddr(loopbackIp);
                                return request;
                            }))
                    .andExpect(status().isOk());
        }

        // 4th health check from loopback is throttled (no blanket exemption)
        mockMvc.perform(get("/api/health")
                        .with(request -> {
                            request.setRemoteAddr(loopbackIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));
    }

    @Test
    @DisplayName("Tier 1 Market Comparison: Multi-locality POST weighted costing enforces 1 token per locality")
    void comparisonPostWeightedRateLimiting() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());
        String clientIp = "192.168.100.30";

        // Comparison capacity is 4.
        // Send a request with 2 localities -> costs 2 tokens (leaves 2).
        LocationComparisonRequest twoLocRequest = new LocationComparisonRequest(
                List.of("Whitefield", "Marathahalli"), 2, "apartment", "semi-furnished", 800, 1500
        );

        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(twoLocRequest))
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        // Send a request with 3 localities -> requires 3 tokens, but only 2 remain!
        // Must be rejected with 429 and Retry-After header.
        LocationComparisonRequest threeLocRequest = new LocationComparisonRequest(
                List.of("Whitefield", "Marathahalli", "Indiranagar"), 2, "apartment", "semi-furnished", 800, 1500
        );

        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(threeLocRequest))
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));
    }

    @Test
    @DisplayName("CORS OPTIONS preflight passes through without consuming rate limit tokens, while normal GET consumes tokens")
    void optionsPreflightDoesNotConsumeSearchTokens() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());
        String clientIp = "192.168.100.40";

        // Issue 5 OPTIONS requests against /api/rentals/search (search capacity is only 3)
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(options("/api/rentals/search")
                            .with(request -> {
                                request.setRemoteAddr(clientIp);
                                return request;
                            }))
                    .andExpect(status().isOk());
        }

        // All 3 capacity tokens must still be completely available for GET
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/rentals/search")
                            .param("location", "Whitefield")
                            .with(request -> {
                                request.setRemoteAddr(clientIp);
                                return request;
                            }))
                    .andExpect(status().isOk());
        }

        // 4th GET request must be rejected with 429
        mockMvc.perform(get("/api/rentals/search")
                        .param("location", "Whitefield")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));
    }

    @Test
    @DisplayName("Invalid GET BHK parameter is rejected with HTTP 400 without consuming comparison tokens")
    void invalidGetBhkDoesNotConsumeComparisonTokens() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());
        String clientIp = "192.168.100.50";

        // Issue invalid GET request with malformed BHK (capacity is 4)
        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Marathahalli")
                        .param("bhk", "not-a-number")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("INVALID_PARAMETERS")));

        // Full 4 tokens must remain. Execute two 2-locality requests (2 + 2 = 4 tokens)
        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Marathahalli")
                        .param("bhk", "2")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Marathahalli")
                        .param("bhk", "2")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        // 5th token must be throttled with 429
        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Marathahalli")
                        .param("bhk", "2")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    @DisplayName("Invalid POST comparison request is rejected with HTTP 400 without consuming tokens")
    void invalidPostComparisonDoesNotConsumeTokens() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());
        String clientIp = "192.168.100.60";

        // Invalid POST request with only 1 locality (requires 2..5)
        LocationComparisonRequest invalidRequest = new LocationComparisonRequest(
                List.of("Whitefield"), 2, "apartment", "semi-furnished", 800, 1500
        );

        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest))
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("INVALID_PARAMETERS")));

        // Full 4 tokens must remain. Execute two valid 2-locality requests (2 + 2 = 4 tokens)
        LocationComparisonRequest validRequest = new LocationComparisonRequest(
                List.of("Whitefield", "Marathahalli"), 2, "apartment", "semi-furnished", 800, 1500
        );

        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest))
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest))
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        // Further request must be throttled with 429
        mockMvc.perform(post("/api/v1/market-comparison")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest))
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    @DisplayName("Valid GET comparison consumes correct weighted token count and throttles when exhausted")
    void validGetComparisonConsumesWeightedTokens() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());
        String clientIp = "192.168.100.70";

        // Capacity is 4. Request with 2 localities costs 2 tokens (2 remaining).
        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Marathahalli")
                        .param("bhk", "2")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        // Next request with 3 localities requires 3 tokens, but only 2 remain!
        mockMvc.perform(get("/api/v1/market-comparison")
                        .param("locations", "Whitefield,Marathahalli,Indiranagar")
                        .param("bhk", "2")
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));
    }

    @Test
    @DisplayName("Tier 6 Finance: Throttles budget, affordability, and stress-test endpoints once capacity is exhausted")
    void financeEndpointsRateLimiting() throws Exception {
        String clientIp = "192.168.100.80";

        String budgetPayload = "{\"monthlyIncome\":95000,\"customHousingRatioPercentage\":30}";
        String affordabilityPayload = "{\"property\":{\"monthlyRent\":28000},\"userProfile\":{\"monthlyIncome\":95000}}";

        // Capacity is 3: consume all 3 tokens across budget, affordability, and stress-test routes
        mockMvc.perform(post("/api/v1/finance/budget/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetPayload)
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/finance/affordability/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(affordabilityPayload)
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/finance/stress-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(affordabilityPayload)
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isOk());

        // 4th finance request must be rejected with 429 RATE_LIMIT_EXCEEDED
        mockMvc.perform(post("/api/v1/finance/stress-test")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(affordabilityPayload)
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status", is(429)))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")))
                .andExpect(jsonPath("$.path", is("/api/v1/finance/stress-test")));
    }

    @Test
    @DisplayName("Matrix parameters, trailing slashes, and repeated slashes cannot bypass rate-limit buckets")
    void matrixParamsAndSlashVariationsCannotBypassRateLimiting() throws Exception {
        Mockito.when(serpApiClient.search(anyString())).thenReturn(new SerpApiResponse());

        // Search tier capacity is 3; alternate raw and matrix-param / slash variants on the same IP
        String searchIp = "192.168.100.90";
        mockMvc.perform(get("/api/rentals/search;x=1").param("location", "Whitefield")
                        .with(req -> { req.setRemoteAddr(searchIp); return req; }))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/market-baseline;x=1").param("locality", "Whitefield")
                        .with(req -> { req.setRemoteAddr(searchIp); return req; }))
                .andExpect(status().isOk());
        // Trailing slash route hits Spring MVC 404 after consuming the shared SEARCH bucket token
        mockMvc.perform(get("/api/rentals/search/").param("location", "Whitefield")
                        .with(req -> { req.setRemoteAddr(searchIp); return req; }))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/rentals/search;bypass=true").param("location", "Whitefield")
                        .with(req -> { req.setRemoteAddr(searchIp); return req; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));

        // Finance tier capacity is 3 with matrix parameter inside path segment
        String financeIp = "192.168.100.91";
        String budgetPayload = "{\"monthlyIncome\":95000,\"customHousingRatioPercentage\":30}";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/finance/budget;x=1/calculate")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(budgetPayload)
                            .with(req -> { req.setRemoteAddr(financeIp); return req; }))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/v1/finance/budget;x=1/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(budgetPayload)
                        .with(req -> { req.setRemoteAddr(financeIp); return req; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));

        // Comparison tier bypasses filter cleanly even with matrix parameter, and still throttles in controller (capacity=4)
        String comparisonIp = "192.168.100.92";
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/api/v1/market-comparison;x=1")
                            .param("locations", "Whitefield,Marathahalli")
                            .param("bhk", "2")
                            .with(req -> { req.setRemoteAddr(comparisonIp); return req; }))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/v1/market-comparison;x=1")
                        .param("locations", "Whitefield,Marathahalli")
                        .param("bhk", "2")
                        .with(req -> { req.setRemoteAddr(comparisonIp); return req; }))
                .andExpect(status().isTooManyRequests());

        // Advisor path with matrix param on version segment still maps to AI_ADVISOR (verify filter tier mapping directly too)
        RateLimitingFilter filter = new RateLimitingFilter(null, null);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/v1;x=1/finance/advisor/diagnose"))
                .isEqualTo(RateLimitTier.AI_ADVISOR);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/v1/rentals/search;foo=bar"))
                .isEqualTo(RateLimitTier.DATABASE); // /api/v1/rentals/{id} detail lookup
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/v1/rentals;foo=bar/"))
                .isEqualTo(RateLimitTier.SEARCH);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/health"))
                .isEqualTo(RateLimitTier.HEALTH);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/health;check=1"))
                .isEqualTo(RateLimitTier.HEALTH);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/v1/market-comparison"))
                .isEqualTo(RateLimitTier.COMPARISON);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/unmapped/future-endpoint"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/;x=1/api/unknown"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/%3Bx=1/api/unknown"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/;x=1/api/v1/rentals/search"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/;x=1/api/v1/finance/advisor/diagnose"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/;x=1/api/v1/market-comparison"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/;x=1/health"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/api/%3Bx=1/health"))
                .isEqualTo(RateLimitTier.DATABASE);
        org.assertj.core.api.Assertions.assertThat(filter.mapUriToTier("/index.html"))
                .isNull();
    }

    @Test
    @DisplayName("Matrix-only path segments fail closed through servlet filter without exempting or bypassing")
    void matrixOnlySegmentsFailClosedInServletFilter() throws Exception {
        // 1. /;x=1/api/unknown must be rate-limited under DATABASE (capacity=3) -> 4th fails with 429
        String malformedUnknownIp = "192.168.100.96";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/;x=1/api/unknown")
                            .with(req -> { req.setRemoteAddr(malformedUnknownIp); return req; }))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/;x=1/api/unknown")
                        .with(req -> { req.setRemoteAddr(malformedUnknownIp); return req; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));

        // 2. /;x=1/api/v1/rentals/search must fail closed to DATABASE (capacity=3) -> 4th fails with 429
        String malformedSearchIp = "192.168.100.97";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/;x=1/api/v1/rentals/search")
                            .with(req -> { req.setRemoteAddr(malformedSearchIp); return req; }))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/;x=1/api/v1/rentals/search")
                        .with(req -> { req.setRemoteAddr(malformedSearchIp); return req; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));

        // 3. /api/;x=1/health must NOT consume HEALTH tier; shares DATABASE bucket (3) -> 4th request hits 429,
        // while a legitimate /api/health request on another IP succeeds normally under HEALTH tier
        String malformedHealthIp = "192.168.100.98";
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/;x=1/health")
                            .with(req -> { req.setRemoteAddr(malformedHealthIp); return req; }))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(get("/api/;x=1/health")
                        .with(req -> { req.setRemoteAddr(malformedHealthIp); return req; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));

        // Normal /api/health remains 200 OK even on the same IP whose DATABASE bucket is exhausted
        mockMvc.perform(get("/api/health")
                        .with(req -> { req.setRemoteAddr(malformedHealthIp); return req; }))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Unmatched /api/** endpoints fail closed to DATABASE rate limit instead of bypassing")
    void unmatchedApiRoutesFailClosedToDatabaseTier() throws Exception {
        String clientIp = "192.168.100.95";

        // Capacity for DATABASE is 3: requests to unmapped /api/** return 404 for first 3, then 429 on 4th
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(get("/api/v1/unmapped-probe")
                            .with(req -> { req.setRemoteAddr(clientIp); return req; }))
                    .andExpect(status().isNotFound());
        }

        mockMvc.perform(get("/api/v1/unmapped-probe")
                        .with(req -> { req.setRemoteAddr(clientIp); return req; }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.error", is("RATE_LIMIT_EXCEEDED")));
    }
}
