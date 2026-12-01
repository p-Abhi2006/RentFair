package com.rentfair.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.ai.dto.LlmCompletionRequest;
import com.rentfair.ai.dto.LlmCompletionResponse;
import com.rentfair.ai.provider.GeminiLlmProvider;
import com.rentfair.config.GeminiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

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

        provider = new GeminiLlmProvider(restClient, properties, objectMapper);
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
    @DisplayName("Handles HTTP 429 quota exhaustion gracefully")
    void testQuotaExceededFailure() {
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=test-gemini-key-12345"))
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
}
