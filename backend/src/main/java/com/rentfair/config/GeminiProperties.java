package com.rentfair.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/**
 * Configuration properties for Google Gemini API integration.
 * API keys and sensitive settings are read exclusively from environment variables or properties.
 */
@Component
@ConfigurationProperties(prefix = "gemini")
public class GeminiProperties {

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models";
    private static final String DEFAULT_MODEL = "gemini-3.8-flash";
    private static final String DEFAULT_THINKING_LEVEL = "LOW";
    private static final Set<String> VALID_THINKING_LEVELS = Set.of("MINIMAL", "LOW", "MEDIUM", "HIGH");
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
     * Returns a normalized thinking level (MINIMAL, LOW, MEDIUM, HIGH) or null if disabled (OFF/NONE/blank).
     */
    public String getThinkingLevel() {
        if (thinkingLevel == null) {
            return null;
        }
        String normalized = thinkingLevel.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || "NONE".equals(normalized) || "OFF".equals(normalized)) {
            return null;
        }
        return VALID_THINKING_LEVELS.contains(normalized) ? normalized : DEFAULT_THINKING_LEVEL;
    }

    public void setThinkingLevel(String thinkingLevel) {
        if (thinkingLevel == null) {
            this.thinkingLevel = null;
            return;
        }
        String normalized = thinkingLevel.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty() || "NONE".equals(normalized) || "OFF".equals(normalized)) {
            this.thinkingLevel = "";
        } else if (VALID_THINKING_LEVELS.contains(normalized)) {
            this.thinkingLevel = normalized;
        } else {
            this.thinkingLevel = DEFAULT_THINKING_LEVEL;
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
