package com.rentfair.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.ai.dto.LlmCompletionRequest;
import com.rentfair.ai.dto.LlmCompletionResponse;
import com.rentfair.ai.provider.GeminiLlmProvider;
import com.rentfair.config.GeminiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GeminiLlmProviderTest {

    private GeminiProperties properties;
    private GeminiLlmProvider provider;
    private MockRestServiceServer mockServer;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        properties = new GeminiProperties();
        properties.setApiKey("test-gemini-key-12345");
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta/models");
        properties.setModel("gemini-3.8-flash");
        properties.setTimeoutSeconds(5);

        objectMapper = new ObjectMapper();

        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();
        RestClient restClient = builder.build();

        provider = new GeminiLlmProvider(restClient, properties, objectMapper, new long[]{10L, 10L});
    }

    @Test
    @DisplayName("Successfully parses valid Gemini completion response")
    void testSuccessfulGeminiCompletion() {
        String mockResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "The lease is financially viable with comfortable cash flow margin."
                      }
                    ],
                    "role": "model"
                  },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andRespond(withSuccess(mockResponse, MediaType.APPLICATION_JSON));

        LlmCompletionRequest request = new LlmCompletionRequest("System Instruction", "Tenant Context");
        LlmCompletionResponse response = provider.generateCompletion(request);

        mockServer.verify();

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("The lease is financially viable with comfortable cash flow margin.", response.getContent());
        assertEquals("GEMINI", response.getProviderName());
        assertEquals("gemini-3.8-flash", response.getModelName());
    }

    @Test
    @DisplayName("Returns failure when API key is unconfigured without initiating network request")
    void testMissingApiKey() {
        properties.setApiKey(null);
        assertFalse(provider.isAvailable());

        LlmCompletionRequest request = new LlmCompletionRequest("System", "User");
        LlmCompletionResponse response = provider.generateCompletion(request);

        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("API key is not configured"));
    }

    @Test
    @DisplayName("Handles HTTP 429 quota exhaustion gracefully after 2 retries")
    void testQuotaExceededFailure() {
        mockServer.expect(ExpectedCount.times(3), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Resource has been exhausted (e.g. check quota).\"}}"));

        LlmCompletionRequest request = new LlmCompletionRequest("System", "User");
        LlmCompletionResponse response = provider.generateCompletion(request);

        mockServer.verify();

        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("429"));
    }

    @Test
    @DisplayName("Retries transient HTTP 503 and succeeds on third attempt")
    void testRetryOn503ThenSuccess() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345";
        String successResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Recovered after transient overload." }
                    ]
                  }
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.times(2), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 503, \"status\": \"UNAVAILABLE\"}}"));

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(successResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertTrue(response.isSuccess());
        assertEquals("Recovered after transient overload.", response.getContent());
        assertEquals("gemini-3.8-flash", response.getModelName());
    }

    @Test
    @DisplayName("Retries transient HTTP 429 and succeeds on second attempt")
    void testRetryOn429ThenSuccess() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345";
        String successResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Succeeded on retry after rate limit." }
                    ]
                  }
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 429}}"));

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(successResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertTrue(response.isSuccess());
        assertEquals("Succeeded on retry after rate limit.", response.getContent());
    }

    @Test
    @DisplayName("Stops retrying after 2 retries on persistent HTTP 503")
    void testExhaustsRetriesOnPersistent503() {
        mockServer.expect(ExpectedCount.times(3), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 503, \"message\": \"High demand\"}}"));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("503"));
    }

    @Test
    @DisplayName("Handles HTTP 401/403 authorization failures safely")
    void testAuthorizationFailure() {
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"API_KEY_INVALID\"}}"));

        LlmCompletionRequest request = new LlmCompletionRequest("System", "User");
        LlmCompletionResponse response = provider.generateCompletion(request);

        mockServer.verify();

        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("authorization failed"));
    }

    @Test
    @DisplayName("Handles HTTP 500 server error safely")
    void testServerErrorFailure() {
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError()
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"message\": \"Internal backend error.\"}}"));

        LlmCompletionRequest request = new LlmCompletionRequest("System", "User");
        LlmCompletionResponse response = provider.generateCompletion(request);

        mockServer.verify();

        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("Gemini service error"));
    }

    @Test
    @DisplayName("Safely handles empty or malformed model candidates")
    void testMalformedOrEmptyCandidates() {
        String malformedResponse = """
            {
              "candidates": []
            }
            """;

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(malformedResponse, MediaType.APPLICATION_JSON));

        LlmCompletionRequest request = new LlmCompletionRequest("System", "User");
        LlmCompletionResponse response = provider.generateCompletion(request);

        mockServer.verify();

        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("Empty response text"));
    }

    @Test
    @DisplayName("Parses valid UTF-8 JSON body returned with application/octet-stream content type")
    void testOctetStreamResponse() {
        String rawJson = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Rent of ₹28,000 is manageable within your budget." }
                    ]
                  }
                }
              ]
            }
            """;

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andRespond(withSuccess(rawJson.getBytes(StandardCharsets.UTF_8), MediaType.APPLICATION_OCTET_STREAM));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertTrue(response.isSuccess());
        assertEquals("Rent of ₹28,000 is manageable within your budget.", response.getContent());
        assertEquals("gemini-3.8-flash", response.getModelName());
    }

    @Test
    @DisplayName("Fails cleanly without throwing when non-JSON octet-stream body is unparseable")
    void testUnparseableOctetStreamResponse() {
        byte[] garbage = "<html>502 Bad Gateway unexpected non-json payload</html>".getBytes(StandardCharsets.UTF_8);

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(garbage, MediaType.APPLICATION_OCTET_STREAM));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("Empty response text"));
    }

    @Test
    @DisplayName("Retries transient connection reset and succeeds on third attempt")
    void testRetryOnConnectionResetThenSuccess() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345";
        String successResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "Recovered after connection reset." }
                    ]
                  }
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.times(2), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(req -> {
                    throw new SocketException("Connection reset");
                });

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(successResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertTrue(response.isSuccess());
        assertEquals("Recovered after connection reset.", response.getContent());
    }

    @Test
    @DisplayName("Retries read timeouts up to 2 times and masks API key on failure")
    void testRetryOnReadTimeoutAndExhaustion() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345";

        mockServer.expect(ExpectedCount.times(3), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(req -> {
                    throw new SocketTimeoutException("Read timed out for ?key=test-gemini-key-12345");
                });

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("timed out"));
        assertFalse(response.getErrorMessage().contains("test-gemini-key-12345"));
    }
}
