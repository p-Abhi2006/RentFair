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
import org.springframework.web.client.RestClientException;

import java.io.EOFException;
import java.io.IOException;
import java.io.UncheckedIOException;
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
    @DisplayName("Successfully parses valid Gemini completion response and serializes systemInstruction + thinkingConfig")
    void testSuccessfulGeminiCompletion() {
        String mockResponse = """
            {
              "modelVersion": "gemini-3.8-flash",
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
              ],
              "usageMetadata": {
                "promptTokenCount": 140,
                "thoughtsTokenCount": 32,
                "candidatesTokenCount": 48,
                "totalTokenCount": 220
              }
            }
            """;

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(header("x-goog-api-key", "test-gemini-key-12345"))
                .andExpect(req -> assertNull(req.getURI().getRawQuery(), "Gemini endpoint URL must not carry query credentials"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value("System Instruction"))
                .andExpect(jsonPath("$.system_instruction").doesNotExist())
                .andExpect(jsonPath("$.generationConfig.maxOutputTokens").value(2048))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("LOW"))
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
        mockServer.expect(ExpectedCount.times(3), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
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
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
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
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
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
        mockServer.expect(ExpectedCount.times(3), requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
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
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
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
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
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

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(malformedResponse, MediaType.APPLICATION_JSON));

        LlmCompletionRequest request = new LlmCompletionRequest("System", "User");
        LlmCompletionResponse response = provider.generateCompletion(request);

        mockServer.verify();

        assertNotNull(response);
        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("Empty candidates"));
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

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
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

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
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
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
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
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

        mockServer.expect(ExpectedCount.times(3), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-gemini-key-12345"))
                .andExpect(req -> assertFalse(req.getURI().toString().contains("key=")))
                .andRespond(req -> {
                    throw new SocketTimeoutException("Read timed out with x-goog-api-key=test-gemini-key-12345 and ?key=test-gemini-key-12345");
                });

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("timed out"));
        assertFalse(response.getErrorMessage().contains("test-gemini-key-12345"));
    }

    @Test
    @DisplayName("Filters out internal thought parts and retains only visible candidate text")
    void testMixedThoughtAndVisibleParts() {
        String mixedResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "thought": true, "text": "Internal calculation check: 28000 / 95000 = 29.5%." },
                      { "text": "Rent of ₹28,000 keeps housing outflow within sustainable limits." }
                    ]
                  },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.once(),
                        requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(mixedResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertTrue(response.isSuccess());
        assertEquals("Rent of ₹28,000 keeps housing outflow within sustainable limits.", response.getContent());
        assertFalse(response.getContent().contains("Internal calculation check"));
    }

    @Test
    @DisplayName("Treats thought-only parts as empty visible response and fails cleanly")
    void testThoughtOnlyPartsRejected() {
        String thoughtOnly = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "thought": true, "text": "Reasoning without producing final user prose." }
                    ]
                  },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.once(),
                        requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(thoughtOnly, MediaType.APPLICATION_JSON));

        LlmCompletionResponse response = provider.generateCompletion(new LlmCompletionRequest("System", "User"));

        mockServer.verify();

        assertFalse(response.isSuccess());
        assertTrue(response.getErrorMessage().contains("Empty response text"));
    }

    @Test
    @DisplayName("Rejects MAX_TOKENS and SAFETY finishReasons as unsuccessful completions")
    void testNonStopFinishReasonsRejected() {
        String maxTokensJson = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": "Partial cut-off sentence..." } ] },
                  "finishReason": "MAX_TOKENS"
                }
              ]
            }
            """;

        String safetyJson = """
            {
              "candidates": [
                {
                  "content": { "parts": [] },
                  "finishReason": "SAFETY"
                }
              ]
            }
            """;

        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(maxTokensJson, MediaType.APPLICATION_JSON));

        LlmCompletionResponse maxTokResp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertFalse(maxTokResp.isSuccess());
        assertTrue(maxTokResp.getErrorMessage().contains("MAX_TOKENS"));

        mockServer.reset();
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(safetyJson, MediaType.APPLICATION_JSON));

        LlmCompletionResponse safetyResp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertFalse(safetyResp.isSuccess());
        assertTrue(safetyResp.getErrorMessage().contains("SAFETY"));
    }

    @Test
    @DisplayName("Does not retry permanent HTTP 400 or 404 client errors")
    void testPermanentClientErrorsNotRetried() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 400, \"message\": \"Invalid thinkingLevel parameter.\"}}"));

        LlmCompletionResponse badReqResp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertFalse(badReqResp.isSuccess());
        assertTrue(badReqResp.getErrorMessage().contains("HTTP 400"));

        mockServer.reset();
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 404, \"message\": \"Model not found.\"}}"));

        LlmCompletionResponse notFoundResp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertFalse(notFoundResp.isSuccess());
        assertTrue(notFoundResp.getErrorMessage().contains("HTTP 404"));
    }

    @Test
    @DisplayName("Rejects placeholder API key without making network requests and omits thinkingConfig when OFF")
    void testPlaceholderKeyRejectedAndThinkingConfigDisabled() {
        properties.setApiKey("your_gemini_api_key_here");
        assertFalse(provider.isAvailable());
        LlmCompletionResponse placeholderResp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        assertFalse(placeholderResp.isSuccess());
        mockServer.verify();

        // Now set valid key and turn thinkingLevel OFF
        properties.setApiKey("test-gemini-key-12345");
        properties.setThinkingLevel("OFF");

        String okResponse = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": "Concise response." } ] },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.once(),
                        requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
                .andExpect(header("x-goog-api-key", "test-gemini-key-12345"))
                .andExpect(req -> assertFalse(req.getURI().toString().contains("key=")))
                .andExpect(jsonPath("$.generationConfig.thinkingConfig").doesNotExist())
                .andRespond(withSuccess(okResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse resp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertTrue(resp.isSuccess());
        assertEquals("Concise response.", resp.getContent());
    }

    @Test
    @DisplayName("Retries HTTP 503 followed by response-extraction SocketTimeoutException and succeeds on third attempt")
    void testRetryOn503ThenResponseExtractionTimeoutThenSuccess() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
        String successResponse = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": "Recovered after 503 and body read timeout." } ] },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\": {\"code\": 503, \"message\": \"High demand\"}}"));

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(req -> {
                    throw new RestClientException(
                            "Error while extracting response for type [byte[]] and content type [application/octet-stream]",
                            new SocketTimeoutException("Read timed out")
                    );
                });

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(successResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse resp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();

        assertTrue(resp.isSuccess());
        assertEquals("Recovered after 503 and body read timeout.", resp.getContent());
        assertEquals("gemini-3.8-flash", resp.getModelName());
    }

    @Test
    @DisplayName("Retries EOFException wrapped in RestClientException and fails cleanly on exhaustion with masked key")
    void testEofExceptionWrappedInRestClientExceptionRetriesAndExhaustsSafely() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
        String successResponse = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": "Succeeded after EOF retry." } ] },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(req -> {
                    throw new RestClientException(
                            "Error while extracting response for type [byte[]] and content type [application/octet-stream]",
                            new EOFException("Unexpected end of stream")
                    );
                });

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(successResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse recovered = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertTrue(recovered.isSuccess());
        assertEquals("Succeeded after EOF retry.", recovered.getContent());

        // Exhaustion case with sensitive key inside root cause
        mockServer.reset();
        mockServer.expect(ExpectedCount.times(3), requestTo(endpoint))
                .andRespond(req -> {
                    throw new RestClientException(
                            "Error while extracting response for type [byte[]] and content type [application/octet-stream]",
                            new EOFException("Stream truncated with x-goog-api-key=test-gemini-key-12345")
                    );
                });

        LlmCompletionResponse exhausted = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();

        assertFalse(exhausted.isSuccess());
        assertEquals("gemini-3.8-flash", exhausted.getModelName());
        assertTrue(exhausted.getErrorMessage().contains("RestClientException"));
        assertTrue(exhausted.getErrorMessage().contains("EOFException"));
        assertFalse(exhausted.getErrorMessage().contains("test-gemini-key-12345"));
        assertTrue(exhausted.getErrorMessage().contains("***"));
    }

    @Test
    @DisplayName("Classifies UncheckedIOException accurately: retries transient stream failures, rejects non-transient I/O")
    void testUncheckedIoExceptionClassification() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";
        String successResponse = """
            {
              "candidates": [
                {
                  "content": { "parts": [ { "text": "Recovered after UncheckedIOException." } ] },
                  "finishReason": "STOP"
                }
              ]
            }
            """;

        // Transient UncheckedIOException (EOFException cause) retries and recovers
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(req -> {
                    throw new UncheckedIOException("Stream read failed", new EOFException("Premature EOF"));
                });
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(successResponse, MediaType.APPLICATION_JSON));

        LlmCompletionResponse recovered = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertTrue(recovered.isSuccess());
        assertEquals("Recovered after UncheckedIOException.", recovered.getContent());

        // Non-transient UncheckedIOException does not retry
        mockServer.reset();
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(req -> {
                    throw new UncheckedIOException("Non-transient error", new IOException("Permission denied"));
                });

        LlmCompletionResponse failed = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();
        assertFalse(failed.isSuccess());
        assertTrue(failed.getErrorMessage().contains("UncheckedIOException"));
    }

    @Test
    @DisplayName("Does not retry permanent non-I/O RestClientException and masks secrets in diagnostics")
    void testNonIoRestClientExceptionDoesNotRetryAndMasksKeys() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(req -> {
                    throw new RestClientException(
                            "Non-IO extraction failure",
                            new IllegalStateException("Unexpected parser failure for key=test-gemini-key-12345")
                    );
                });

        LlmCompletionResponse resp = provider.generateCompletion(new LlmCompletionRequest("System", "User"));
        mockServer.verify();

        assertFalse(resp.isSuccess());
        assertTrue(resp.getErrorMessage().contains("RestClientException"));
        assertTrue(resp.getErrorMessage().contains("IllegalStateException"));
        assertFalse(resp.getErrorMessage().contains("test-gemini-key-12345"));
        assertTrue(resp.getErrorMessage().contains("***"));
    }

    @Test
    @DisplayName("Prefers response modelVersion for provenance when differing, falls back to configured model when missing or blank")
    void testResolvedModelVersionPrecedenceAndFallback() {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

        // 1. Matching modelVersion
        String matchingBody = """
            {
              "modelVersion": "gemini-3.8-flash",
              "candidates": [{ "content": { "parts": [{ "text": "Match." }] }, "finishReason": "STOP" }]
            }
            """;
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(matchingBody, MediaType.APPLICATION_JSON));
        LlmCompletionResponse matching = provider.generateCompletion(new LlmCompletionRequest("Sys", "User"));
        mockServer.verify();
        assertTrue(matching.isSuccess());
        assertEquals("gemini-3.8-flash", matching.getModelName());

        // 2. Differing resolved modelVersion (e.g., gemini-3.5-flash-lite-001)
        mockServer.reset();
        String differingBody = """
            {
              "modelVersion": "gemini-3.5-flash-lite-001",
              "candidates": [{ "content": { "parts": [{ "text": "Resolved." }] }, "finishReason": "STOP" }]
            }
            """;
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(differingBody, MediaType.APPLICATION_JSON));
        LlmCompletionResponse differing = provider.generateCompletion(new LlmCompletionRequest("Sys", "User"));
        mockServer.verify();
        assertTrue(differing.isSuccess());
        assertEquals("gemini-3.5-flash-lite-001", differing.getModelName());

        // 3. Missing modelVersion falls back to configured model
        mockServer.reset();
        String missingBody = """
            {
              "candidates": [{ "content": { "parts": [{ "text": "Missing version." }] }, "finishReason": "STOP" }]
            }
            """;
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(missingBody, MediaType.APPLICATION_JSON));
        LlmCompletionResponse missing = provider.generateCompletion(new LlmCompletionRequest("Sys", "User"));
        mockServer.verify();
        assertTrue(missing.isSuccess());
        assertEquals("gemini-3.8-flash", missing.getModelName());

        // 4. Blank/whitespace modelVersion falls back to configured model
        mockServer.reset();
        String blankBody = """
            {
              "modelVersion": "   ",
              "candidates": [{ "content": { "parts": [{ "text": "Blank version." }] }, "finishReason": "STOP" }]
            }
            """;
        mockServer.expect(ExpectedCount.once(), requestTo(endpoint))
                .andRespond(withSuccess(blankBody, MediaType.APPLICATION_JSON));
        LlmCompletionResponse blank = provider.generateCompletion(new LlmCompletionRequest("Sys", "User"));
        mockServer.verify();
        assertTrue(blank.isSuccess());
        assertEquals("gemini-3.8-flash", blank.getModelName());
    }
}
