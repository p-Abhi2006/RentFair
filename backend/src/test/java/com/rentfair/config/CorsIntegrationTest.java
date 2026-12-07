package com.rentfair.config;

import com.rentfair.client.SerpApiClient;
import com.rentfair.client.dto.SerpApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "rentfair.rate-limit.enabled=true",
        "rentfair.rate-limit.tiers.health.capacity=2",
        "rentfair.rate-limit.tiers.health.refill-tokens=1",
        "rentfair.rate-limit.tiers.health.refill-duration-seconds=60"
})
class CorsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SerpApiClient serpApiClient;

    @Test
    @DisplayName("Preflight OPTIONS from http://localhost:3001 is permitted on /api/rentals/search")
    void preflightFromPort3001Allowed() throws Exception {
        mockMvc.perform(options("/api/rentals/search")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3001")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3001"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("GET /api/rentals/search from http://localhost:3001 includes Access-Control-Allow-Origin")
    void getSearchFromPort3001Allowed() throws Exception {
        SerpApiResponse mockResponse = new SerpApiResponse();
        mockResponse.setOrganicResults(List.of());
        Mockito.when(serpApiClient.search(anyString())).thenReturn(mockResponse);

        mockMvc.perform(get("/api/rentals/search")
                        .param("location", "Indiranagar")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3001"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3001"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("GET /api/rentals/search from http://localhost:3000 remains permitted")
    void getSearchFromPort3000RemainsAllowed() throws Exception {
        mockMvc.perform(options("/api/rentals/search")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("Disallowed origin is rejected without Access-Control-Allow-Origin header")
    void disallowedOriginRejected() throws Exception {
        mockMvc.perform(get("/api/rentals/search")
                        .param("location", "Indiranagar")
                        .header(HttpHeaders.ORIGIN, "http://evil.example.com"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS));
    }

    @Test
    @DisplayName("Allowed cross-origin responses expose Retry-After header including on HTTP 429")
    void rateLimitedResponseExposesRetryAfterHeaderToBrowser() throws Exception {
        String clientIp = "198.51.100.77";

        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/api/health")
                            .header(HttpHeaders.ORIGIN, "http://localhost:3001")
                            .with(req -> {
                                req.setRemoteAddr(clientIp);
                                return req;
                            }))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3001"))
                    .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Retry-After")));
        }

        mockMvc.perform(get("/api/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3001")
                        .with(req -> {
                            req.setRemoteAddr(clientIp);
                            return req;
                        }))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3001"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, containsString("Retry-After")));
    }
}
