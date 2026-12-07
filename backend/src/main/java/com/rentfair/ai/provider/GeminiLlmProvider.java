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
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeoutException;

/**
 * Concrete {@link LlmProvider} for Google Gemini models via Spring 6.1 {@link RestClient}.
 * Encapsulates credentials, request payload serialization, response validation, bounded retry with jitter,
 * and safe error isolation without exposing API keys or sensitive tenant data.
 */
@Component
@Primary
public class GeminiLlmProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmProvider.class);
    private static final String PROVIDER_NAME = "GEMINI";
    private static final long[] DEFAULT_RETRY_DELAYS_MS = new long[]{1000L, 2000L};
    private static final long MAX_JITTER_MS = 250L;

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
        String configuredModel = properties != null ? properties.getModel() : "unknown";

        if (!isAvailable()) {
            return LlmCompletionResponse.failure(
                    "Gemini API key is not configured.",
                    configuredModel,
                    PROVIDER_NAME,
                    0
            );
        }

        if (request == null || (request.getUserPrompt() == null && request.getSystemInstruction() == null)) {
            return LlmCompletionResponse.failure(
                    "Invalid prompt payload: request is empty.",
                    configuredModel,
                    PROVIDER_NAME,
                    0
            );
        }

        long start = System.currentTimeMillis();
        Map<String, Object> payload = buildGeminiPayload(request);
        String apiKey = properties.getApiKey();
        String uri = UriComponentsBuilder.fromHttpUrl(properties.getBaseUrl())
                .pathSegment(configuredModel + ":generateContent")
                .build()
                .toUriString();

        int maxAttempts = 1 + retryDelaysMs.length;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                ResponseEntity<byte[]> responseEntity = executeSingleRequest(uri, apiKey, payload);
                int statusCode = responseEntity.getStatusCode().value();
                byte[] rawBytes = responseEntity.getBody();
                String rawResponse = rawBytes != null ? new String(rawBytes, StandardCharsets.UTF_8) : "";
                long latency = System.currentTimeMillis() - start;

                ParsedGeminiResult parsed = parseGeminiResponse(rawResponse, statusCode);
                if (!parsed.valid()) {
                    log.warn("Gemini model '{}' returned unusable response (HTTP {}, finishReason={}, blockReason={}, modelVersion={}, latency={} ms, reason={}): body='{}'",
                            configuredModel,
                            statusCode,
                            parsed.finishReason(),
                            parsed.blockReason(),
                            parsed.modelVersion(),
                            latency,
                            parsed.failureReason(),
                            sanitizeBodyPreview(rawResponse));
                    return LlmCompletionResponse.failure(
                            parsed.failureReason(),
                            configuredModel,
                            PROVIDER_NAME,
                            latency
                    );
                }

                String resolvedModel = resolveModelName(parsed.modelVersion(), configuredModel);
                logUsageDiagnostics(configuredModel, parsed, latency);
                return LlmCompletionResponse.success(parsed.visibleText().trim(), resolvedModel, PROVIDER_NAME, latency);

            } catch (GeminiApiException e) {
                if (isRetryableStatus(e.getStatusCode()) && attempt < maxAttempts) {
                    long delayMs = computeJitteredDelay(retryDelaysMs[attempt - 1]);
                    log.warn("Gemini API returned transient HTTP {} (attempt {}/{}). Retrying in {} ms...",
                            e.getStatusCode(), attempt, maxAttempts, delayMs);
                    if (!sleepBeforeRetry(delayMs)) {
                        long latency = System.currentTimeMillis() - start;
                        return LlmCompletionResponse.failure(
                                "Gemini retry interrupted after HTTP " + e.getStatusCode() + ".",
                                configuredModel,
                                PROVIDER_NAME,
                                latency
                        );
                    }
                    continue;
                }

                long latency = System.currentTimeMillis() - start;
                log.warn("Gemini API error (HTTP {}): {} [latency: {} ms]", e.getStatusCode(), sanitizeKey(e.getMessage()), latency);
                return LlmCompletionResponse.failure(sanitizeKey(e.getMessage()), configuredModel, PROVIDER_NAME, latency);

            } catch (RestClientException | UncheckedIOException e) {
                String diagnostics = formatExceptionDiagnostics(e);
                if (isRetryableNetworkException(e) && attempt < maxAttempts) {
                    long delayMs = computeJitteredDelay(retryDelaysMs[attempt - 1]);
                    log.warn("Gemini API transient transport error (attempt {}/{}): {}. Retrying in {} ms...",
                            attempt, maxAttempts, diagnostics, delayMs);
                    if (!sleepBeforeRetry(delayMs)) {
                        long latency = System.currentTimeMillis() - start;
                        return LlmCompletionResponse.failure(
                                "Gemini retry interrupted after transport error: " + diagnostics,
                                configuredModel,
                                PROVIDER_NAME,
                                latency
                        );
                    }
                    continue;
                }

                long latency = System.currentTimeMillis() - start;
                log.warn("Gemini API transport or extraction failure after {} ms: {}", latency, diagnostics);
                String failureMsg = isTimeoutException(e)
                        ? "Gemini API request timed out after " + properties.getTimeoutSeconds() + " seconds."
                        : "Gemini API communication failure: " + diagnostics;
                return LlmCompletionResponse.failure(
                        failureMsg,
                        configuredModel,
                        PROVIDER_NAME,
                        latency
                );

            } catch (Exception e) {
                long latency = System.currentTimeMillis() - start;
                String diagnostics = formatExceptionDiagnostics(e);
                log.error("Unexpected error communicating with Gemini provider after {} ms: {}", latency, diagnostics);
                return LlmCompletionResponse.failure(
                        "Gemini communication failure: " + diagnostics,
                        configuredModel,
                        PROVIDER_NAME,
                        latency
                );
            }
        }

        long latency = System.currentTimeMillis() - start;
        return LlmCompletionResponse.failure("Gemini retry attempts exhausted.", configuredModel, PROVIDER_NAME, latency);
    }

    private ResponseEntity<byte[]> executeSingleRequest(String uri, String apiKey, Map<String, Object> payload) {
        return restClient.post()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .header("x-goog-api-key", apiKey)
                .body(payload)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, resp) -> {
                    int status = resp.getStatusCode().value();
                    String body = new String(resp.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    if (status == 429) {
                        throw new GeminiApiException("Gemini API rate limit or quota exceeded (HTTP 429).", 429);
                    } else if (status == 401 || status == 403) {
                        throw new GeminiApiException("Gemini API authorization failed (HTTP " + status + "). Check server API key configuration.", status);
                    } else if (status == 404) {
                        throw new GeminiApiException("Gemini model or endpoint not found (HTTP 404): " + sanitizeBodyPreview(body), 404);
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
            if (current instanceof SocketTimeoutException
                    || current instanceof TimeoutException
                    || current instanceof EOFException) {
                return true;
            }
            if (current instanceof InterruptedIOException) {
                return !Thread.currentThread().isInterrupted();
            }
            if (current instanceof SocketException && !(current instanceof ConnectException)) {
                return true;
            }
            if (current instanceof IOException
                    || current instanceof UncheckedIOException
                    || current instanceof ResourceAccessException) {
                String msg = current.getMessage() != null ? current.getMessage().toLowerCase(Locale.ROOT) : "";
                if (msg.contains("connection reset")
                        || msg.contains("broken pipe")
                        || msg.contains("read timed out")
                        || msg.contains("timed out")
                        || msg.contains("timeout")
                        || msg.contains("unexpected end of file")
                        || msg.contains("unexpected end of stream")
                        || msg.contains("premature eof")
                        || msg.contains("stream closed")
                        || msg.contains("stream is closed")) {
                    return true;
                }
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

    private long computeJitteredDelay(long baseDelayMs) {
        if (baseDelayMs <= 0) {
            return 0L;
        }
        long cappedJitter = Math.min(MAX_JITTER_MS, Math.max(1L, baseDelayMs / 4));
        long jitter = ThreadLocalRandom.current().nextLong(0L, cappedJitter + 1L);
        return baseDelayMs + jitter;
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

    protected Map<String, Object> buildGeminiPayload(LlmCompletionRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();

        // System Instruction using documented camelCase field
        if (request.getSystemInstruction() != null && !request.getSystemInstruction().trim().isEmpty()) {
            Map<String, Object> sysInstruction = new LinkedHashMap<>();
            List<Map<String, String>> parts = new ArrayList<>();
            Map<String, String> part = new HashMap<>();
            part.put("text", request.getSystemInstruction());
            parts.add(part);
            sysInstruction.put("parts", parts);
            payload.put("systemInstruction", sysInstruction);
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

        String thinkingLevel = properties.getThinkingLevel();
        if (thinkingLevel != null && !thinkingLevel.isBlank()) {
            Map<String, Object> thinkingConfig = new LinkedHashMap<>();
            thinkingConfig.put("thinkingLevel", thinkingLevel);
            genConfig.put("thinkingConfig", thinkingConfig);
        }

        payload.put("generationConfig", genConfig);

        return payload;
    }

    private ParsedGeminiResult parseGeminiResponse(String rawJson, int statusCode) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return ParsedGeminiResult.invalid("Empty response body returned from Gemini model.", null, null, null, null);
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            String modelVersion = readOptionalText(root.path("modelVersion"));
            String blockReason = readOptionalText(root.path("promptFeedback").path("blockReason"));
            UsageStats usage = extractUsage(root.path("usageMetadata"));

            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                String msg = blockReason != null
                        ? "Gemini blocked prompt or returned no candidates (" + blockReason + ")."
                        : "Empty candidates array returned from Gemini model.";
                return ParsedGeminiResult.invalid(msg, null, blockReason, modelVersion, usage);
            }

            JsonNode firstCandidate = candidates.get(0);
            String finishReason = readOptionalText(firstCandidate.path("finishReason"));
            String normalizedFinishReason = finishReason != null ? finishReason.toUpperCase(Locale.ROOT) : null;

            if (normalizedFinishReason != null && !"STOP".equals(normalizedFinishReason)) {
                return ParsedGeminiResult.invalid(
                        "Gemini completion ended with non-STOP finishReason: " + normalizedFinishReason + ".",
                        normalizedFinishReason,
                        blockReason,
                        modelVersion,
                        usage
                );
            }

            JsonNode contentParts = firstCandidate.path("content").path("parts");
            if (!contentParts.isArray() || contentParts.isEmpty()) {
                return ParsedGeminiResult.invalid(
                        "Empty response text returned from Gemini model.",
                        normalizedFinishReason,
                        blockReason,
                        modelVersion,
                        usage
                );
            }

            StringBuilder sb = new StringBuilder();
            for (JsonNode part : contentParts) {
                if (part.path("thought").asBoolean(false)) {
                    continue;
                }
                sb.append(part.path("text").asText(""));
            }

            String visibleText = sb.toString();
            if (visibleText.trim().isEmpty()) {
                return ParsedGeminiResult.invalid(
                        "Empty response text returned from Gemini model.",
                        normalizedFinishReason,
                        blockReason,
                        modelVersion,
                        usage
                );
            }

            return ParsedGeminiResult.valid(visibleText, normalizedFinishReason, blockReason, modelVersion, usage);
        } catch (Exception e) {
            log.warn("Failed to parse Gemini JSON payload (HTTP {}): body='{}' [error={}]",
                    statusCode, sanitizeBodyPreview(rawJson), sanitizeKey(e.getMessage()));
            return ParsedGeminiResult.invalid(
                    "Empty response text returned from Gemini model.",
                    null,
                    null,
                    null,
                    null
            );
        }
    }

    private UsageStats extractUsage(JsonNode usageNode) {
        if (usageNode == null || usageNode.isMissingNode() || usageNode.isNull()) {
            return null;
        }
        return new UsageStats(
                readOptionalInt(usageNode.path("promptTokenCount")),
                readOptionalInt(usageNode.path("thoughtsTokenCount")),
                readOptionalInt(usageNode.path("candidatesTokenCount")),
                readOptionalInt(usageNode.path("totalTokenCount"))
        );
    }

    private String resolveModelName(String responseModelVersion, String configuredModel) {
        if (responseModelVersion != null && !responseModelVersion.trim().isEmpty()) {
            return responseModelVersion.trim();
        }
        return configuredModel;
    }

    private void logUsageDiagnostics(String configuredModel, ParsedGeminiResult parsed, long latencyMs) {
        UsageStats u = parsed.usage();
        log.info("Gemini completion succeeded (model={}, modelVersion={}, finishReason={}, latencyMs={}, promptTokens={}, thoughtTokens={}, outputTokens={}, totalTokens={})",
                configuredModel,
                parsed.modelVersion() != null ? parsed.modelVersion() : "unspecified",
                parsed.finishReason() != null ? parsed.finishReason() : "unspecified",
                latencyMs,
                u != null ? u.promptTokens() : null,
                u != null ? u.thoughtsTokens() : null,
                u != null ? u.candidatesTokens() : null,
                u != null ? u.totalTokens() : null);
    }

    private String readOptionalText(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asText("").trim();
        return text.isEmpty() ? null : text;
    }

    private Integer readOptionalInt(JsonNode node) {
        return node != null && node.isNumber() ? node.asInt() : null;
    }

    private String sanitizeBodyPreview(String body) {
        if (body == null || body.trim().isEmpty()) {
            return "No error details returned.";
        }
        String sanitized = sanitizeKey(body);
        return sanitized.length() > 200 ? sanitized.substring(0, 200) + "..." : sanitized;
    }

    private String formatExceptionDiagnostics(Throwable t) {
        if (t == null) {
            return "Unknown error";
        }
        String topClass = t.getClass().getSimpleName();
        String topMsg = sanitizeDiagnosticText(t.getMessage());

        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root == t) {
            return topMsg.isEmpty() ? topClass : topClass + ": " + topMsg;
        }
        String rootClass = root.getClass().getSimpleName();
        String rootMsg = sanitizeDiagnosticText(root.getMessage());
        String rootPart = rootMsg.isEmpty() ? rootClass : rootClass + ": " + rootMsg;
        return topMsg.isEmpty()
                ? topClass + " (cause=" + rootPart + ")"
                : topClass + ": " + topMsg + " (cause=" + rootPart + ")";
    }

    private String sanitizeDiagnosticText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return "";
        }
        String sanitized = sanitizeKey(text.trim());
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
        sanitized = sanitized.replaceAll("(?i)(x-goog-api-key[=:\\s]+)[^\\s,;\"'>\\]]+", "$1***");
        return sanitized.replaceAll("(?i)((?:api_)?key=)[^&\\s\"'>]+", "$1***");
    }

    private record UsageStats(Integer promptTokens, Integer thoughtsTokens, Integer candidatesTokens, Integer totalTokens) {
    }

    private record ParsedGeminiResult(
            boolean valid,
            String visibleText,
            String finishReason,
            String blockReason,
            String modelVersion,
            UsageStats usage,
            String failureReason
    ) {
        static ParsedGeminiResult valid(String visibleText, String finishReason, String blockReason, String modelVersion, UsageStats usage) {
            return new ParsedGeminiResult(true, visibleText, finishReason, blockReason, modelVersion, usage, null);
        }

        static ParsedGeminiResult invalid(String failureReason, String finishReason, String blockReason, String modelVersion, UsageStats usage) {
            return new ParsedGeminiResult(false, null, finishReason, blockReason, modelVersion, usage, failureReason);
        }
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
