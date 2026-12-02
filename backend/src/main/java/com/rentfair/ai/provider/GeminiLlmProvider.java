package com.rentfair.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rentfair.ai.dto.LlmCompletionRequest;
import com.rentfair.ai.dto.LlmCompletionResponse;
import com.rentfair.config.GeminiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeoutException;

/**
 * Concrete {@link LlmProvider} for Google Gemini models via Spring 6.1 {@link RestClient}.
 * Encapsulates credentials, request payload serialization, response parsing, and error isolation.
 */
@Component
@Primary
public class GeminiLlmProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmProvider.class);
    private static final String PROVIDER_NAME = "GEMINI";
    private static final long[] DEFAULT_RETRY_DELAYS_MS = new long[]{1000L, 2000L};

    private final GeminiProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final long[] retryDelaysMs;

    @Autowired
    public GeminiLlmProvider(GeminiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.retryDelaysMs = DEFAULT_RETRY_DELAYS_MS;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int timeout = properties.getTimeoutSeconds() > 0 ? properties.getTimeoutSeconds() : 15;
        requestFactory.setConnectTimeout(Duration.ofSeconds(timeout));
        requestFactory.setReadTimeout(Duration.ofSeconds(timeout));

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

    public GeminiLlmProvider(RestClient restClient, GeminiProperties properties, ObjectMapper objectMapper) {
        this(restClient, properties, objectMapper, DEFAULT_RETRY_DELAYS_MS);
    }

    public GeminiLlmProvider(RestClient restClient, GeminiProperties properties, ObjectMapper objectMapper, long[] retryDelaysMs) {
        this.restClient = restClient;
        this.properties = properties;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.retryDelaysMs = retryDelaysMs != null ? retryDelaysMs.clone() : DEFAULT_RETRY_DELAYS_MS;
    }

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean isAvailable() {
        return properties != null && properties.isConfigured();
    }

    @Override
    public LlmCompletionResponse generateCompletion(LlmCompletionRequest request) {
        if (!isAvailable()) {
            return LlmCompletionResponse.failure(
                    "Gemini API key is not configured.",
                    properties != null ? properties.getModel() : "unknown",
                    PROVIDER_NAME,
                    0
            );
        }

        if (request == null || (request.getUserPrompt() == null && request.getSystemInstruction() == null)) {
            return LlmCompletionResponse.failure(
                    "Invalid prompt payload: request is empty.",
                    properties.getModel(),
                    PROVIDER_NAME,
                    0
            );
        }

        long start = System.currentTimeMillis();
        Map<String, Object> payload = buildGeminiPayload(request);
        String uri = UriComponentsBuilder.fromHttpUrl(properties.getBaseUrl())
                .pathSegment(properties.getModel() + ":generateContent")
                .queryParam("key", properties.getApiKey())
                .build()
                .toUriString();

        int maxAttempts = 1 + retryDelaysMs.length;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                ResponseEntity<byte[]> responseEntity = executeSingleRequest(uri, payload);
                int statusCode = responseEntity.getStatusCode().value();
                byte[] rawBytes = responseEntity.getBody();
                String rawResponse = rawBytes != null ? new String(rawBytes, StandardCharsets.UTF_8) : "";
                long latency = System.currentTimeMillis() - start;
                String text = parseGeminiResponseText(rawResponse, statusCode);

                if (text == null || text.trim().isEmpty()) {
                    log.warn("Gemini model '{}' returned an unparseable or empty candidate text response (HTTP {}, latency: {} ms): body='{}'",
                            properties.getModel(), statusCode, latency, sanitizeBodyPreview(rawResponse));
                    return LlmCompletionResponse.failure(
                            "Empty response text returned from Gemini model.",
                            properties.getModel(),
                            PROVIDER_NAME,
                            latency
                    );
                }

                return LlmCompletionResponse.success(text.trim(), properties.getModel(), PROVIDER_NAME, latency);

            } catch (GeminiApiException e) {
                if (isRetryableStatus(e.getStatusCode()) && attempt < maxAttempts) {
                    long delayMs = retryDelaysMs[attempt - 1];
                    log.warn("Gemini API returned transient HTTP {} (attempt {}/{}). Retrying in {} ms...",
                            e.getStatusCode(), attempt, maxAttempts, delayMs);
                    if (!sleepBeforeRetry(delayMs)) {
                        long latency = System.currentTimeMillis() - start;
                        return LlmCompletionResponse.failure(
                                "Gemini retry interrupted after HTTP " + e.getStatusCode() + ".",
                                properties.getModel(),
                                PROVIDER_NAME,
                                latency
                        );
                    }
                    continue;
                }

                long latency = System.currentTimeMillis() - start;
                log.warn("Gemini API error (HTTP {}): {} [latency: {} ms]", e.getStatusCode(), sanitizeKey(e.getMessage()), latency);
                return LlmCompletionResponse.failure(sanitizeKey(e.getMessage()), properties.getModel(), PROVIDER_NAME, latency);

            } catch (ResourceAccessException e) {
                String safeError = sanitizeKey(e.getMessage());
                if (isRetryableNetworkException(e) && attempt < maxAttempts) {
                    long delayMs = retryDelaysMs[attempt - 1];
                    log.warn("Gemini API transient network error (attempt {}/{}): {}. Retrying in {} ms...",
                            attempt, maxAttempts, safeError, delayMs);
                    if (!sleepBeforeRetry(delayMs)) {
                        long latency = System.currentTimeMillis() - start;
                        return LlmCompletionResponse.failure(
                                "Gemini retry interrupted after network error: " + safeError,
                                properties.getModel(),
                                PROVIDER_NAME,
                                latency
                        );
                    }
                    continue;
                }

                long latency = System.currentTimeMillis() - start;
                log.warn("Gemini API connection timeout or network failure after {} ms: {}", latency, safeError);
                String failureMsg = isTimeoutException(e)
                        ? "Gemini API request timed out after " + properties.getTimeoutSeconds() + " seconds."
                        : "Gemini API network failure: " + safeError;
                return LlmCompletionResponse.failure(
                        failureMsg,
                        properties.getModel(),
                        PROVIDER_NAME,
                        latency
                );

            } catch (Exception e) {
                long latency = System.currentTimeMillis() - start;
                String safeError = sanitizeKey(e.getMessage());
                log.error("Unexpected error communicating with Gemini provider after {} ms: {}", latency, safeError);
                return LlmCompletionResponse.failure(
                        "Gemini communication failure: " + safeError,
                        properties.getModel(),
                        PROVIDER_NAME,
                        latency
                );
            }
        }

        long latency = System.currentTimeMillis() - start;
        return LlmCompletionResponse.failure("Gemini retry attempts exhausted.", properties.getModel(), PROVIDER_NAME, latency);
    }

    private ResponseEntity<byte[]> executeSingleRequest(String uri, Map<String, Object> payload) {
        return restClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, resp) -> {
                    int status = resp.getStatusCode().value();
                    String body = new String(resp.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    if (status == 429) {
                        throw new GeminiApiException("Gemini API rate limit or quota exceeded (HTTP 429).", 429);
                    } else if (status == 401 || status == 403) {
                        throw new GeminiApiException("Gemini API authorization failed (HTTP " + status + "). Check server API key configuration.", status);
                    } else if (status == 400) {
                        throw new GeminiApiException("Gemini API rejected request payload (HTTP 400): " + sanitizeBodyPreview(body), 400);
                    } else {
                        throw new GeminiApiException("Gemini service error (HTTP " + status + "): " + sanitizeBodyPreview(body), status);
                    }
                })
                .toEntity(byte[].class);
    }

    private boolean isRetryableStatus(int statusCode) {
        return statusCode == 503 || statusCode == 429;
    }

    private boolean isRetryableNetworkException(Throwable t) {
        Throwable current = t;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof TimeoutException) {
                return true;
            }
            if (current instanceof SocketException && !(current instanceof ConnectException)) {
                return true;
            }
            String msg = current.getMessage() != null ? current.getMessage().toLowerCase(Locale.ROOT) : "";
            if (msg.contains("connection reset") || msg.contains("read timed out")
                    || msg.contains("timed out") || msg.contains("timeout")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private boolean isTimeoutException(Throwable t) {
        Throwable current = t;
        while (current != null) {
            if (current instanceof SocketTimeoutException || current instanceof TimeoutException) {
                return true;
            }
            String msg = current.getMessage() != null ? current.getMessage().toLowerCase(Locale.ROOT) : "";
            if (msg.contains("timed out") || msg.contains("timeout")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private boolean sleepBeforeRetry(long delayMs) {
        if (delayMs <= 0) {
            return true;
        }
        try {
            Thread.sleep(delayMs);
            return true;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private Map<String, Object> buildGeminiPayload(LlmCompletionRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();

        // System Instruction (if provided)
        if (request.getSystemInstruction() != null && !request.getSystemInstruction().trim().isEmpty()) {
            Map<String, Object> sysInstruction = new LinkedHashMap<>();
            List<Map<String, String>> parts = new ArrayList<>();
            Map<String, String> part = new HashMap<>();
            part.put("text", request.getSystemInstruction());
            parts.add(part);
            sysInstruction.put("parts", parts);
            payload.put("system_instruction", sysInstruction);
        }

        // Contents (User role)
        List<Map<String, Object>> contents = new ArrayList<>();
        Map<String, Object> contentItem = new LinkedHashMap<>();
        contentItem.put("role", "user");

        List<Map<String, String>> userParts = new ArrayList<>();
        Map<String, String> userPart = new HashMap<>();
        userPart.put("text", request.getUserPrompt() != null ? request.getUserPrompt() : "");
        userParts.add(userPart);
        contentItem.put("parts", userParts);

        contents.add(contentItem);
        payload.put("contents", contents);

        // Generation Config
        Map<String, Object> genConfig = new LinkedHashMap<>();
        double temp = request.getTemperature() != null ? request.getTemperature() : properties.getTemperature();
        int maxTokens = request.getMaxOutputTokens() != null ? request.getMaxOutputTokens() : properties.getMaxOutputTokens();
        genConfig.put("temperature", temp);
        genConfig.put("maxOutputTokens", maxTokens);
        payload.put("generationConfig", genConfig);

        return payload;
    }

    private String parseGeminiResponseText(String rawJson, int statusCode) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode candidates = root.path("candidates");
            if (candidates.isArray() && !candidates.isEmpty()) {
                JsonNode firstCandidate = candidates.get(0);
                JsonNode contentParts = firstCandidate.path("content").path("parts");
                if (contentParts.isArray() && !contentParts.isEmpty()) {
                    StringBuilder sb = new StringBuilder();
                    for (JsonNode part : contentParts) {
                        if (part.path("thought").asBoolean(false)) {
                            continue;
                        }
                        String text = part.path("text").asText("");
                        sb.append(text);
                    }
                    return sb.toString();
                }
            }
        } catch (Exception e) {
            log.warn("Failed to parse Gemini JSON payload (HTTP {}): body='{}' [error={}]",
                    statusCode, sanitizeBodyPreview(rawJson), sanitizeKey(e.getMessage()));
        }
        return null;
    }

    private String sanitizeBodyPreview(String body) {
        if (body == null || body.trim().isEmpty()) {
            return "No error details returned.";
        }
        String sanitized = sanitizeKey(body);
        return sanitized.length() > 200 ? sanitized.substring(0, 200) + "..." : sanitized;
    }

    private String sanitizeKey(String text) {
        if (text == null) {
            return "";
        }
        String sanitized = text;
        if (properties != null && properties.getApiKey() != null && !properties.getApiKey().trim().isEmpty()) {
            sanitized = sanitized.replace(properties.getApiKey(), "***");
        }
        return sanitized.replaceAll("(?i)((?:api_)?key=)[^&\\s\"'>]+", "$1***");
    }

    public static class GeminiApiException extends RuntimeException {
        private final int statusCode;

        public GeminiApiException(String message, int statusCode) {
            super(message);
            this.statusCode = statusCode;
        }

        public int getStatusCode() {
            return statusCode;
        }
    }
}
