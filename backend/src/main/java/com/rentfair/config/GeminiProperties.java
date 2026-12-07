package com.rentfair.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Configuration properties for Google Gemini API integration.
 * API keys and sensitive settings are read exclusively from environment variables or properties.
 * Validates {@code gemini.thinking-level} against documented model-specific support rather than
 * silently rewriting invalid configuration values.
 */
@Component
@ConfigurationProperties(prefix = "gemini")
public class GeminiProperties {

    private static final Logger log = LoggerFactory.getLogger(GeminiProperties.class);

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models";
    private static final String DEFAULT_MODEL = "gemini-3.8-flash";
    private static final String DEFAULT_THINKING_LEVEL = "LOW";

    private static final Set<String> RECOGNIZED_THINKING_LEVELS = Set.of("MINIMAL", "LOW", "MEDIUM", "HIGH");
    private static final Set<String> DISABLED_THINKING_TOKENS = Set.of("", "OFF", "NONE");

    /**
     * Verified thinkingLevel values from official Google AI documentation (ai.google.dev):
     * gemini-3.8-flash supports LOW, MEDIUM, and HIGH (MINIMAL is not supported).
     */
    private static final Map<String, Set<String>> VERIFIED_MODEL_THINKING_LEVELS = Map.of(
            "gemini-3.8-flash", Set.of("LOW", "MEDIUM", "HIGH")
    );

    private static final Set<String> PLACEHOLDER_KEYS = Set.of(
            "none",
            "null",
            "changeme",
            "your_gemini_api_key_here",
            "your_api_key_here",
            "replace_with_gemini_api_key"
    );

    private String apiKey;
    private String baseUrl = DEFAULT_BASE_URL;
    private String model = DEFAULT_MODEL;
    private String thinkingLevel = DEFAULT_THINKING_LEVEL;
    private int timeoutSeconds = 15;
    private double temperature = 0.2;
    private int maxOutputTokens = 2048;

    @PostConstruct
    public void validate() {
        validateModelAndThinkingLevel(getModel(), thinkingLevel);
    }

    public boolean isConfigured() {
        if (apiKey == null) {
            return false;
        }
        String trimmed = apiKey.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (PLACEHOLDER_KEYS.contains(lower) || (trimmed.startsWith("<") && trimmed.endsWith(">"))) {
            return false;
        }
        return true;
    }

    public String getApiKey() {
        return apiKey != null ? apiKey.trim() : null;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey != null ? apiKey.trim() : null;
    }

    public String getBaseUrl() {
        return baseUrl != null && !baseUrl.trim().isEmpty() ? baseUrl.trim() : DEFAULT_BASE_URL;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl != null && !baseUrl.trim().isEmpty() ? baseUrl.trim() : DEFAULT_BASE_URL;
    }

    public String getModel() {
        return model != null && !model.trim().isEmpty() ? model.trim() : DEFAULT_MODEL;
    }

    public void setModel(String model) {
        this.model = model != null && !model.trim().isEmpty() ? model.trim() : DEFAULT_MODEL;
    }

    /**
     * Returns a normalized verified thinking level (for example {@code LOW}, {@code MEDIUM}, {@code HIGH}
     * for {@code gemini-3.8-flash}) or {@code null} when disabled via {@code OFF}/{@code NONE}/blank.
     */
    public String getThinkingLevel() {
        if (thinkingLevel == null) {
            return null;
        }
        String normalized = thinkingLevel.trim().toUpperCase(Locale.ROOT);
        if (DISABLED_THINKING_TOKENS.contains(normalized)) {
            return null;
        }
        validateModelAndThinkingLevel(getModel(), normalized);
        return normalized;
    }

    public void setThinkingLevel(String thinkingLevel) {
        if (thinkingLevel == null) {
            this.thinkingLevel = null;
            return;
        }
        String normalized = thinkingLevel.trim().toUpperCase(Locale.ROOT);
        if (DISABLED_THINKING_TOKENS.contains(normalized)) {
            this.thinkingLevel = "";
            return;
        }
        if (!RECOGNIZED_THINKING_LEVELS.contains(normalized)) {
            throw new IllegalStateException(
                    "Invalid gemini.thinking-level '" + thinkingLevel + "'. Recognized values are OFF, NONE, LOW, MEDIUM, HIGH (subject to model support)."
            );
        }
        this.thinkingLevel = normalized;
    }

    private void validateModelAndThinkingLevel(String activeModel, String candidateLevel) {
        if (candidateLevel == null) {
            return;
        }
        String normalizedLevel = candidateLevel.trim().toUpperCase(Locale.ROOT);
        if (DISABLED_THINKING_TOKENS.contains(normalizedLevel)) {
            return;
        }

        if (!RECOGNIZED_THINKING_LEVELS.contains(normalizedLevel)) {
            throw new IllegalStateException(
                    "Invalid gemini.thinking-level '" + candidateLevel + "' for model '" + activeModel
                    + "'. Recognized values are OFF, NONE, LOW, MEDIUM, HIGH (subject to model support)."
            );
        }

        String normalizedModel = activeModel != null ? activeModel.trim().toLowerCase(Locale.ROOT) : DEFAULT_MODEL;
        Set<String> supportedForModel = VERIFIED_MODEL_THINKING_LEVELS.get(normalizedModel);
        if (supportedForModel != null && !supportedForModel.contains(normalizedLevel)) {
            throw new IllegalStateException(
                    "Unsupported gemini.thinking-level '" + normalizedLevel + "' for model '" + activeModel
                    + "'. Verified supported values for '" + activeModel + "': "
                    + String.join(", ", supportedForModel) + " (or OFF/NONE to omit thinkingConfig)."
            );
        }

        if (supportedForModel == null) {
            log.warn("Gemini model '{}' does not have a verified thinking-level capability table; using configured value '{}'.",
                    activeModel, normalizedLevel);
        }
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds > 0 ? timeoutSeconds : 15;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public double getTemperature() {
        return temperature >= 0.0 && temperature <= 1.0 ? temperature : 0.2;
    }

    public void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    public int getMaxOutputTokens() {
        return maxOutputTokens > 0 ? maxOutputTokens : 2048;
    }

    public void setMaxOutputTokens(int maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }
}
