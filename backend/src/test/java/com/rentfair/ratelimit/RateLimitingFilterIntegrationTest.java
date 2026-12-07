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
}
